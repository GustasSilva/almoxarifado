package com.almoxarifado.fiscal.nfe.service;

import com.almoxarifado.fiscal.nfe.entity.FinalidadeNota;
import com.almoxarifado.fiscal.nfe.entity.NotaFiscal;
import com.almoxarifado.fiscal.nfe.entity.StatusNotaFiscal;
import com.almoxarifado.fiscal.nfe.provedor.DadosNfe;
import com.almoxarifado.fiscal.nfe.provedor.ProvedorFiscal;
import com.almoxarifado.fiscal.nfe.provedor.RetornoNfe;
import com.almoxarifado.fiscal.nfe.repository.FiscalOutboxRepository;
import com.almoxarifado.fiscal.nfe.repository.NotaFiscalRepository;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.venda.service.VendaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * O trabalho de fundo da emissão: envia o que está no outbox, consulta o que está em processamento
 * e, depois da autorização, baixa XML e DANFE e manda o e-mail. Cada passo numa transação curta,
 * e a chamada à API fica fora delas.
 *
 * Sem resposta da API, a nota fica PROCESSANDO e tenta de novo, cada vez mais espaçado: desistir
 * e emitir outra arriscaria duas notas autorizadas para a mesma venda.
 */
@Slf4j
@Service
public class ProcessadorFiscal {

    private static final int LOTE = 20;
    /** Arquivos e e-mail depois da autorização: passado disso, fica para o pedido manual na tela. */
    private static final int TENTATIVAS_POS_AUTORIZACAO = 20;
    private static final Pattern PROTOCOLO = Pattern.compile("<nProt>([0-9]{15})</nProt>");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final NotaFiscalRepository notaRepository;
    private final FiscalOutboxRepository outboxRepository;
    private final VendaService vendaService;
    private final ProvedorFiscal provedor;
    private final ObjectMapper json;
    private final TransactionTemplate tx;

    public ProcessadorFiscal(NotaFiscalRepository notaRepository, FiscalOutboxRepository outboxRepository,
                             VendaService vendaService, ProvedorFiscal provedor, ObjectMapper json,
                             PlatformTransactionManager transacoes) {
        this.notaRepository = notaRepository;
        this.outboxRepository = outboxRepository;
        this.vendaService = vendaService;
        this.provedor = provedor;
        this.json = json;
        this.tx = new TransactionTemplate(transacoes);
    }

    /** Um ciclo do worker. Erro numa nota não para as outras. */
    public void rodarCiclo() {
        if (!provedor.ativo()) return;
        LocalDateTime agora = LocalDateTime.now();
        for (Long id : em(() -> outboxRepository.pendentes(agora, PageRequest.of(0, LOTE)))) {
            protegido("envio do outbox " + id, () -> enviar(id));
        }
        for (Long id : em(() -> notaRepository.paraConsultar(agora, PageRequest.of(0, LOTE)))) {
            protegido("consulta da nota " + id, () -> consultar(id));
        }
        for (Long id : em(() -> notaRepository.paraCompletar(agora, PageRequest.of(0, LOTE)))) {
            protegido("arquivos da nota " + id, () -> completar(id));
        }
    }

    /** Aviso do webhook: consulta na próxima volta do worker, sem confiar no conteúdo do aviso. */
    public boolean antecipar(String referencia) {
        return Boolean.TRUE.equals(em(() -> notaRepository.findByReferencia(referencia)
                .filter(n -> n.getStatus() == StatusNotaFiscal.PROCESSANDO && n.getEnviadaEm() != null)
                .map(n -> {
                    n.setProximaConsulta(LocalDateTime.now());
                    return true;
                }).orElse(false)));
    }

    // ---- envio ----

    private record Envio(Long notaId, DadosNfe dados) {}

    void enviar(Long outboxId) {
        Envio envio = em(() -> {
            var pedido = outboxRepository.findById(outboxId).orElse(null);
            if (pedido == null || pedido.getProcessadoEm() != null) return null;
            NotaFiscal nota = notaRepository.findById(pedido.getNotaFiscalId()).orElseThrow();
            if (nota.getStatus() != StatusNotaFiscal.PROCESSANDO) {
                pedido.setProcessadoEm(LocalDateTime.now());
                return null;
            }
            return new Envio(nota.getId(), ler(nota.getRequisicao()));
        });
        if (envio == null) return;

        RetornoNfe retorno;
        try {
            retorno = provedor.emitir(envio.dados());
        } catch (ProvedorFiscal.FalhaComunicacao | BusinessException e) {
            em(() -> {
                var pedido = outboxRepository.findById(outboxId).orElseThrow();
                pedido.setTentativas(pedido.getTentativas() + 1);
                LocalDateTime proxima = LocalDateTime.now().plus(espera(pedido.getTentativas()));
                pedido.setProximaTentativa(proxima);
                pedido.setUltimoErro(limitar(e.getMessage(), 1000));
                notaRepository.findById(envio.notaId()).ifPresent(n -> n.setMensagem(limitar(
                        "Sem resposta da API fiscal. Nova tentativa às " + proxima.format(HORA) + ". (" + e.getMessage() + ")", 2000)));
                return null;
            });
            return;
        }
        try {
            em(() -> {
                outboxRepository.findById(outboxId).orElseThrow().setProcessadoEm(LocalDateTime.now());
                NotaFiscal nota = notaRepository.findByIdComLock(envio.notaId()).orElseThrow();
                nota.setEnviadaEm(LocalDateTime.now());
                aplicar(nota, retorno);
                return null;
            });
        } catch (BusinessException e) {
            // Autorizada já no envio, mas o estoque não pôde mudar: segue pela consulta
            em(() -> {
                outboxRepository.findById(outboxId).orElseThrow().setProcessadoEm(LocalDateTime.now());
                NotaFiscal nota = notaRepository.findById(envio.notaId()).orElseThrow();
                nota.setEnviadaEm(LocalDateTime.now());
                adiar(nota, estoqueNaoAtualizado(e));
                return null;
            });
        }
    }

    // ---- consulta ----

    void consultar(Long notaId) {
        String referencia = em(() -> notaRepository.findById(notaId)
                .filter(n -> n.getStatus() == StatusNotaFiscal.PROCESSANDO)
                .map(NotaFiscal::getReferencia).orElse(null));
        if (referencia == null) return;
        RetornoNfe retorno;
        try {
            retorno = provedor.consultar(referencia);
        } catch (ProvedorFiscal.FalhaComunicacao | BusinessException e) {
            em(() -> {
                NotaFiscal nota = notaRepository.findById(notaId).orElseThrow();
                adiar(nota, "Sem resposta da API fiscal: " + e.getMessage());
                return null;
            });
            return;
        }
        try {
            em(() -> {
                aplicar(notaRepository.findByIdComLock(notaId).orElseThrow(), retorno);
                return null;
            });
        } catch (BusinessException e) {
            // Autorizada na SEFAZ, mas o estoque não pôde mudar (saldo mexido por fora): tenta de novo depois
            em(() -> {
                adiar(notaRepository.findById(notaId).orElseThrow(), estoqueNaoAtualizado(e));
                return null;
            });
        }
    }

    /** O resultado vale uma vez só: o worker e o webhook podem trazer a mesma resposta. */
    private void aplicar(NotaFiscal nota, RetornoNfe retorno) {
        if (nota.getStatus() != StatusNotaFiscal.PROCESSANDO) return;
        switch (retorno.situacao()) {
            case PROCESSANDO -> adiar(nota, "Aguardando a SEFAZ.");
            case REJEITADA -> {
                nota.setStatus(StatusNotaFiscal.REJEITADA);
                nota.setMensagem(limitar(retorno.mensagem(), 2000));
                nota.setProximaConsulta(null);
            }
            case AUTORIZADA -> autorizar(nota, retorno);
            case CANCELADA -> {
                // Cancelada fora do sistema antes de a resposta chegar aqui: o estoque nunca baixou
                nota.setStatus(StatusNotaFiscal.CANCELADA);
                nota.setChave(retorno.chave());
                nota.setNumero(retorno.numero());
                nota.setSerie(retorno.serie());
                nota.setMensagem(limitar(retorno.mensagem(), 2000));
                nota.setCanceladaEm(LocalDateTime.now());
                nota.setProximaConsulta(null);
            }
        }
    }

    private void autorizar(NotaFiscal nota, RetornoNfe retorno) {
        if (retorno.chave() == null) {
            throw new ProvedorFiscal.FalhaComunicacao("A API autorizou a nota sem informar a chave.", null);
        }
        nota.setStatus(StatusNotaFiscal.AUTORIZADA);
        nota.setChave(retorno.chave());
        nota.setNumero(retorno.numero());
        nota.setSerie(retorno.serie());
        nota.setMensagem(limitar(retorno.mensagem(), 2000));
        nota.setCaminhoXml(retorno.caminhoXml());
        nota.setCaminhoDanfe(retorno.caminhoDanfe());
        nota.setAutorizadaEm(LocalDateTime.now());
        // Daqui em diante a consulta serve para buscar os arquivos e mandar o e-mail
        nota.setConsultas(0);
        nota.setProximaConsulta(LocalDateTime.now());
        if (nota.getFinalidade() == FinalidadeNota.VENDA) {
            vendaService.concluirFaturamentoPorNfe(nota.getVendaId(), nota.getChave(), nota.getCriadoPor());
        } else {
            vendaService.registrarDevolucaoPorNfe(nota.getVendaId(), nota.getItensDevolvidos(), nota.getObservacao(),
                    nota.getCriadoPor());
        }
    }

    // ---- depois da autorização ----

    private record Pendencia(String referencia, String caminhoXml, String caminhoDanfe, String email) {}

    void completar(Long notaId) {
        Pendencia p = em(() -> notaRepository.findById(notaId).map(n -> new Pendencia(n.getReferencia(),
                n.getXml() == null ? n.getCaminhoXml() : null,
                n.getDanfe() == null ? n.getCaminhoDanfe() : null,
                n.getEmailEnviadoEm() == null && n.getStatus() == StatusNotaFiscal.AUTORIZADA ? n.getEmailDestino() : null))
                .orElse(null));
        if (p == null) return;
        try {
            if (p.caminhoXml() != null) {
                String xml = new String(provedor.baixar(p.caminhoXml()), StandardCharsets.UTF_8);
                em(() -> {
                    NotaFiscal n = notaRepository.findById(notaId).orElseThrow();
                    n.setXml(xml);
                    n.setProtocolo(protocolo(xml));
                    return null;
                });
            }
            if (p.caminhoDanfe() != null) {
                byte[] danfe = provedor.baixar(p.caminhoDanfe());
                em(() -> {
                    notaRepository.findById(notaId).orElseThrow().setDanfe(danfe);
                    return null;
                });
            }
            if (p.email() != null) {
                provedor.enviarEmail(p.referencia(), List.of(p.email()));
                em(() -> {
                    notaRepository.findById(notaId).orElseThrow().setEmailEnviadoEm(LocalDateTime.now());
                    return null;
                });
            }
            em(() -> {
                notaRepository.findById(notaId).orElseThrow().setProximaConsulta(null);
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("Nota {}: arquivos ou e-mail pendentes ({})", notaId, e.getMessage());
            em(() -> {
                NotaFiscal n = notaRepository.findById(notaId).orElseThrow();
                n.setConsultas(n.getConsultas() + 1);
                n.setProximaConsulta(n.getConsultas() >= TENTATIVAS_POS_AUTORIZACAO
                        ? null : LocalDateTime.now().plus(espera(n.getConsultas())));
                return null;
            });
        }
    }

    // ---- apoio ----

    private static String estoqueNaoAtualizado(BusinessException e) {
        return "Autorizada na SEFAZ, mas o estoque não foi atualizado: " + e.getMessage()
                + " Corrija o estoque; o sistema tenta de novo sozinho.";
    }

    private void adiar(NotaFiscal nota, String mensagem) {
        nota.setConsultas(nota.getConsultas() + 1);
        nota.setProximaConsulta(LocalDateTime.now().plus(espera(nota.getConsultas())));
        nota.setMensagem(limitar(mensagem, 2000));
    }

    /** 2 s, 4 s, 8 s... até 30 minutos. */
    static Duration espera(int tentativas) {
        long segundos = 1L << Math.min(Math.max(tentativas, 1), 11);
        return Duration.ofSeconds(Math.min(segundos, 1800));
    }

    static String protocolo(String xml) {
        var m = PROTOCOLO.matcher(xml == null ? "" : xml);
        return m.find() ? m.group(1) : null;
    }

    private DadosNfe ler(String requisicao) {
        try {
            return json.readValue(requisicao, DadosNfe.class);
        } catch (Exception e) {
            throw new IllegalStateException("Requisição da nota ilegível", e);
        }
    }

    private <T> T em(Supplier<T> trabalho) {
        return tx.execute(status -> trabalho.get());
    }

    private static void protegido(String oQue, Runnable trabalho) {
        try {
            trabalho.run();
        } catch (RuntimeException e) {
            log.error("Falha no worker fiscal ({})", oQue, e);
        }
    }

    private static String limitar(String texto, int tamanho) {
        return texto == null || texto.length() <= tamanho ? texto : texto.substring(0, tamanho);
    }
}
