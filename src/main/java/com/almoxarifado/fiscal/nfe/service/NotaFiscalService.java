package com.almoxarifado.fiscal.nfe.service;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.fiscal.nfe.dto.ConfiguracaoFiscalResponse;
import com.almoxarifado.fiscal.nfe.dto.NotaFiscalResponse;
import com.almoxarifado.fiscal.nfe.dto.NotaFiscalResumo;
import com.almoxarifado.fiscal.nfe.entity.*;
import com.almoxarifado.fiscal.nfe.provedor.DadosNfe;
import com.almoxarifado.fiscal.nfe.provedor.ProvedorFiscal;
import com.almoxarifado.fiscal.nfe.provedor.RetornoEvento;
import com.almoxarifado.fiscal.nfe.repository.FiscalOutboxRepository;
import com.almoxarifado.fiscal.nfe.repository.NotaFiscalRepository;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import com.almoxarifado.venda.dto.DevolucaoRequest;
import com.almoxarifado.venda.entity.DocumentoVenda;
import com.almoxarifado.venda.entity.StatusVenda;
import com.almoxarifado.venda.entity.Venda;
import com.almoxarifado.venda.service.VendaService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Emissão de NF-e pela API fiscal. Pedir a nota só grava: a nota PROCESSANDO e o pedido de envio (outbox) nascem
 * juntos, e o {@link ProcessadorFiscal} envia e acompanha. O estoque só muda quando a SEFAZ autoriza.
 */
@Service
@RequiredArgsConstructor
public class NotaFiscalService {

    /** Prazo da SEFAZ para cancelar a NF-e depois da autorização. */
    static final int HORAS_PARA_CANCELAR = 24;
    static final int MAXIMO_CARTAS = 20;

    private final NotaFiscalRepository notaRepository;
    private final FiscalOutboxRepository outboxRepository;
    private final VendaService vendaService;
    private final MontadorNfe montador;
    private final ProvedorFiscal provedor;
    private final UsuarioRepository usuarioRepository;
    private final ObjectMapper json;

    public ConfiguracaoFiscalResponse configuracao() {
        return new ConfiguracaoFiscalResponse(provedor.ativo(), provedor.nome(), provedor.ativo() ? provedor.ambiente() : null);
    }

    @Transactional(readOnly = true)
    public Page<NotaFiscalResumo> listar(Long vendaId, Pageable pageable) {
        return notaRepository.listar(vendaId, pageable);
    }

    @Transactional(readOnly = true)
    public NotaFiscalResponse buscar(Long id) {
        return NotaFiscalResponse.from(buscarEntidade(id));
    }

    /** Fatura o pedido confirmado com NF-e. O pedido segue confirmado, com a reserva, até a SEFAZ responder. */
    @Transactional
    public NotaFiscalResponse emitirVenda(Long vendaId) {
        exigirAtivo();
        Venda venda = vendaService.travar(vendaId);
        if (venda.getStatus() != StatusVenda.CONFIRMADA) {
            throw new BusinessException("Só o pedido confirmado é faturado com NF-e.");
        }
        exigirSemProcessamento(venda);
        String referencia = referencia("venda", venda);
        var dados = montador.venda(venda, referencia);
        vendaService.exigirPagamentoPossivel(venda);
        NotaFiscal nota = nova(venda, FinalidadeNota.VENDA, dados);
        return NotaFiscalResponse.from(nota);
    }

    /** NF-e de entrada da devolução. O que volta entra no estoque quando a SEFAZ autoriza. */
    @Transactional
    public NotaFiscalResponse emitirDevolucao(Long vendaId, DevolucaoRequest request) {
        exigirAtivo();
        Venda venda = vendaService.travar(vendaId);
        exigirSemProcessamento(venda);
        Map<Long, java.math.BigDecimal> itens = vendaService.conferirDevolucao(venda, request.itens());
        if (venda.getDocumento() != DocumentoVenda.NOTA_SISTEMA) {
            throw new BusinessException("A NF-e de devolução referencia a NF-e da venda, e esta venda não tem NF-e emitida pelo sistema. "
                    + "Registre a devolução sem nota.");
        }
        String referencia = referencia("devolucao", venda);
        var dados = montador.devolucao(venda, itens, referencia);
        vendaService.exigirCaixaParaDevolucao(venda);
        NotaFiscal nota = nova(venda, FinalidadeNota.DEVOLUCAO, dados);
        nota.getItensDevolvidos().putAll(itens);
        nota.setObservacao(Texto.vazioParaNulo(request.motivo()));
        return NotaFiscalResponse.from(nota);
    }

    /**
     * Cancela a NF-e da venda na SEFAZ (até 24 horas). O estoque volta e o pedido fica confirmado de novo,
     * com a reserva: dá para emitir outra nota ou cancelar o pedido.
     */
    @Transactional
    public NotaFiscalResponse cancelar(Long id, String justificativa) {
        NotaFiscal nota = travar(id);
        if (nota.getFinalidade() != FinalidadeNota.VENDA) {
            throw new BusinessException("Só a NF-e de venda se cancela por aqui.");
        }
        if (nota.getStatus() != StatusNotaFiscal.AUTORIZADA) {
            throw new BusinessException("Só nota autorizada pode ser cancelada.");
        }
        if (nota.getAutorizadaEm().plusHours(HORAS_PARA_CANCELAR).isBefore(LocalDateTime.now())) {
            throw new BusinessException("Passou o prazo de 24 horas para cancelar. Emita a NF-e de devolução.");
        }
        Venda venda = vendaService.travar(nota.getVendaId());
        vendaService.exigirEstornoPossivel(venda);
        Usuario usuario = usuarioLogado();

        String texto = justificativa.trim();
        RetornoEvento retorno = comunicar(() -> provedor.cancelar(nota.getReferencia(), texto));
        registrarEvento(nota, TipoEvento.CANCELAMENTO, texto, retorno, usuario);
        nota.setStatus(StatusNotaFiscal.CANCELADA);
        nota.setCanceladaEm(LocalDateTime.now());
        vendaService.estornarFaturamentoPorNfe(venda.getId(), usuario);
        return NotaFiscalResponse.from(nota);
    }

    /** Corrige dado que não muda valor, quantidade nem quem compra e quem vende (regra da SEFAZ). */
    @Transactional
    public NotaFiscalResponse cartaCorrecao(Long id, String correcao) {
        NotaFiscal nota = travar(id);
        if (nota.getStatus() != StatusNotaFiscal.AUTORIZADA) {
            throw new BusinessException("Carta de correção só em nota autorizada.");
        }
        long cartas = nota.getEventos().stream().filter(e -> e.getTipo() == TipoEvento.CARTA_CORRECAO).count();
        if (cartas >= MAXIMO_CARTAS) {
            throw new BusinessException("Esta nota já tem " + MAXIMO_CARTAS + " cartas de correção, o máximo da SEFAZ.");
        }
        String texto = correcao.trim();
        RetornoEvento retorno = comunicar(() -> provedor.cartaCorrecao(nota.getReferencia(), texto));
        registrarEvento(nota, TipoEvento.CARTA_CORRECAO, texto, retorno, usuarioLogado());
        return NotaFiscalResponse.from(nota);
    }

    @Transactional
    public NotaFiscalResponse enviarEmail(Long id, String email) {
        NotaFiscal nota = buscarEntidade(id);
        if (nota.getStatus() != StatusNotaFiscal.AUTORIZADA && nota.getStatus() != StatusNotaFiscal.CANCELADA) {
            throw new BusinessException("Só nota autorizada vai por e-mail.");
        }
        String destino = Texto.vazioParaNulo(email) != null ? email.trim() : nota.getEmailDestino();
        if (destino == null) {
            throw new BusinessException("O cliente não tem e-mail no cadastro. Informe um.");
        }
        comunicar(() -> provedor.enviarEmail(nota.getReferencia(), List.of(destino)));
        nota.setEmailEnviadoEm(LocalDateTime.now());
        return NotaFiscalResponse.from(nota);
    }

    /** DANFE em PDF. Se ainda não veio da API, busca agora. */
    @Transactional
    public byte[] danfe(Long id) {
        NotaFiscal nota = buscarEntidade(id);
        if (nota.getDanfe() == null) {
            nota.setDanfe(baixar(nota.getCaminhoDanfe(), "O DANFE"));
        }
        return nota.getDanfe();
    }

    @Transactional
    public Arquivo xml(Long id) {
        NotaFiscal nota = buscarEntidade(id);
        if (nota.getXml() == null) {
            nota.setXml(new String(baixar(nota.getCaminhoXml(), "O XML"), StandardCharsets.UTF_8));
            nota.setProtocolo(ProcessadorFiscal.protocolo(nota.getXml()));
        }
        return new Arquivo(nome(nota) + ".xml", nota.getXml().getBytes(StandardCharsets.UTF_8));
    }

    @Transactional
    public Arquivo xmlEvento(Long notaId, Long eventoId) {
        EventoNotaFiscal evento = evento(notaId, eventoId);
        if (evento.getXml() == null) {
            evento.setXml(new String(baixar(evento.getCaminhoXml(), "O XML do evento"), StandardCharsets.UTF_8));
        }
        String sufixo = evento.getTipo() == TipoEvento.CANCELAMENTO ? "cancelamento" : "cce-" + evento.getSequencia();
        return new Arquivo(nome(evento.getNota()) + "-" + sufixo + ".xml", evento.getXml().getBytes(StandardCharsets.UTF_8));
    }

    @Transactional
    public byte[] pdfEvento(Long notaId, Long eventoId) {
        EventoNotaFiscal evento = evento(notaId, eventoId);
        if (evento.getPdf() == null) {
            evento.setPdf(baixar(evento.getCaminhoPdf(), "O PDF da carta de correção"));
        }
        return evento.getPdf();
    }

    public record Arquivo(String nome, byte[] conteudo) {}

    // ---- regras internas ----

    private NotaFiscal nova(Venda venda, FinalidadeNota finalidade, DadosNfe dados) {
        NotaFiscal nota = new NotaFiscal();
        nota.setReferencia(dados.referencia());
        nota.setVendaId(venda.getId());
        nota.setFinalidade(finalidade);
        nota.setStatus(StatusNotaFiscal.PROCESSANDO);
        nota.setAmbiente(provedor.ambiente());
        nota.setProvedor(provedor.nome());
        nota.setDestinatario(venda.getCliente().getNome());
        nota.setEmailDestino(Texto.vazioParaNulo(venda.getCliente().getEmail()));
        nota.setValorTotal(dados.valorTotal());
        nota.setRequisicao(paraJson(dados));
        nota.setMensagem("Na fila para envio.");
        nota.setCriadoPor(usuarioLogado());
        notaRepository.save(nota);

        FiscalOutbox envio = new FiscalOutbox();
        envio.setNotaFiscalId(nota.getId());
        outboxRepository.save(envio);
        return nota;
    }

    private void registrarEvento(NotaFiscal nota, TipoEvento tipo, String texto, RetornoEvento retorno, Usuario usuario) {
        EventoNotaFiscal evento = new EventoNotaFiscal();
        evento.setNota(nota);
        evento.setTipo(tipo);
        evento.setSequencia(retorno.sequencia());
        evento.setTexto(texto);
        evento.setMensagem(retorno.mensagem() == null || retorno.mensagem().length() <= 500
                ? retorno.mensagem() : retorno.mensagem().substring(0, 500));
        evento.setCaminhoXml(retorno.caminhoXml());
        evento.setCaminhoPdf(retorno.caminhoPdf());
        evento.setCriadoPor(usuario);
        // O evento já vale na SEFAZ: se o arquivo não vier agora, vem quando alguém pedir
        tentarBaixar(retorno.caminhoXml(), b -> evento.setXml(new String(b, StandardCharsets.UTF_8)));
        tentarBaixar(retorno.caminhoPdf(), evento::setPdf);
        nota.getEventos().add(evento);
        // Grava já, para a resposta sair com o id do evento
        notaRepository.saveAndFlush(nota);
    }

    private void tentarBaixar(String caminho, Consumer<byte[]> destino) {
        if (caminho == null) return;
        try {
            destino.accept(provedor.baixar(caminho));
        } catch (RuntimeException ignorado) {
            // fica o caminho para depois
        }
    }

    private byte[] baixar(String caminho, String oQue) {
        if (caminho == null) {
            throw new BusinessException(oQue + " ainda não está disponível: a nota não foi autorizada.");
        }
        return comunicar(() -> provedor.baixar(caminho));
    }

    /** Sem resposta da API numa ação de tela: vira mensagem para o usuário tentar de novo. */
    private <T> T comunicar(java.util.function.Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (ProvedorFiscal.FalhaComunicacao e) {
            throw new BusinessException("A API fiscal não respondeu. Tente de novo em instantes. (" + e.getMessage() + ")");
        }
    }

    private void comunicar(Runnable chamada) {
        comunicar(() -> {
            chamada.run();
            return null;
        });
    }

    private void exigirAtivo() {
        if (!provedor.ativo()) {
            throw new BusinessException("A emissão de NF-e não está configurada. Veja FISCAL_PROVEDOR no .env.");
        }
    }

    private void exigirSemProcessamento(Venda venda) {
        if (notaRepository.existsByVendaIdAndStatus(venda.getId(), StatusNotaFiscal.PROCESSANDO)) {
            throw new BusinessException("Já há uma NF-e desta venda em processamento. Aguarde a resposta da SEFAZ.");
        }
    }

    /** Única por envio: uma nota recusada volta com outra referência, e um banco zerado não reaproveita a antiga. */
    private static String referencia(String tipo, Venda venda) {
        return tipo + "-" + venda.getNumero() + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static String nome(NotaFiscal nota) {
        return nota.getChave() != null ? nota.getChave() + "-nfe" : nota.getReferencia();
    }

    private String paraJson(DadosNfe dados) {
        try {
            return json.writeValueAsString(dados);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private EventoNotaFiscal evento(Long notaId, Long eventoId) {
        return buscarEntidade(notaId).getEventos().stream()
                .filter(e -> e.getId().equals(eventoId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Evento da nota", eventoId));
    }

    private NotaFiscal travar(Long id) {
        return notaRepository.findByIdComLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nota fiscal", id));
    }

    private NotaFiscal buscarEntidade(Long id) {
        return notaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nota fiscal", id));
    }

    private Usuario usuarioLogado() {
        var email = SecurityContextHolder.getContext().getAuthentication().getName();
        return usuarioRepository.findByEmail(email).orElseThrow();
    }
}
