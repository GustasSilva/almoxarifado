package com.almoxarifado.financeiro.service;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.repository.ClienteRepository;
import com.almoxarifado.entrada.entity.NotaEntrada;
import com.almoxarifado.entrada.xml.NfeLida;
import com.almoxarifado.financeiro.dto.*;
import com.almoxarifado.financeiro.entity.*;
import com.almoxarifado.financeiro.repository.TituloRepository;
import com.almoxarifado.fornecedor.repository.FornecedorRepository;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import com.almoxarifado.venda.entity.Venda;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * Contas a receber e a pagar. A receber nascem da venda a prazo, uma por parcela; a pagar, das duplicatas
 * da nota de compra. As duas também podem ser lançadas à mão.
 */
@Service
@RequiredArgsConstructor
public class TituloService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TituloRepository tituloRepository;
    private final ClienteRepository clienteRepository;
    private final FornecedorRepository fornecedorRepository;
    private final UsuarioRepository usuarioRepository;
    private final CaixaService caixaService;

    @Transactional(readOnly = true)
    public Page<TituloResponse> listar(TipoTitulo tipo, String situacao, String busca, Pageable pageable) {
        String termo = Texto.vazioParaNulo(busca) == null ? null : "%" + busca.trim().toLowerCase() + "%";
        return tituloRepository.listar(tipo, situacao, termo, LocalDate.now(), pageable).map(TituloResponse::from);
    }

    @Transactional(readOnly = true)
    public ResumoTitulosResponse resumo(TipoTitulo tipo) {
        LocalDate hoje = LocalDate.now();
        BigDecimal aberto = tituloRepository.emAberto(tipo);
        BigDecimal vencido = tituloRepository.emAbertoAntes(tipo, hoje);
        BigDecimal ate7 = tituloRepository.emAbertoAntes(tipo, hoje.plusDays(8)).subtract(vencido);
        return new ResumoTitulosResponse(aberto, vencido, ate7);
    }

    @Transactional(readOnly = true)
    public TituloResponse buscar(Long id) {
        return TituloResponse.from(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public List<TituloResponse> daVenda(Long vendaId) {
        return tituloRepository.findByVendaIdOrderByParcela(vendaId).stream().map(TituloResponse::from).toList();
    }

    @Transactional
    public TituloResponse criar(TituloRequest request) {
        Titulo t = new Titulo();
        t.setTipo(request.tipo());
        preencher(t, request);
        t.setEmissao(LocalDate.now());
        t.setCriadoPor(usuarioLogado());
        return TituloResponse.from(tituloRepository.save(t));
    }

    /** Muda vencimento, valor e descrição enquanto ninguém pagou nada. */
    @Transactional
    public TituloResponse atualizar(Long id, TituloRequest request) {
        Titulo t = travar(id);
        if (t.getStatus() != StatusTitulo.ABERTO || t.temBaixaAtiva()) {
            throw new BusinessException("Só conta em aberto e sem pagamento pode ser alterada.");
        }
        if (request.tipo() != t.getTipo()) {
            throw new BusinessException("Conta a receber não vira conta a pagar. Cancele e lance outra.");
        }
        if (t.getVendaId() != null && request.valor().compareTo(t.getValor()) != 0) {
            throw new BusinessException("O valor da parcela vem da venda e não muda aqui. Só o vencimento.");
        }
        preencher(t, request);
        return TituloResponse.from(t);
    }

    @Transactional
    public TituloResponse cancelar(Long id) {
        Titulo t = travar(id);
        if (t.getStatus() != StatusTitulo.ABERTO) {
            throw new BusinessException("Só conta em aberto pode ser cancelada.");
        }
        if (t.getVendaId() != null) {
            throw new BusinessException("Parcela de venda não se cancela por aqui: registre a devolução ou cancele a NF-e.");
        }
        if (t.temBaixaAtiva()) {
            throw new BusinessException("Esta conta já tem pagamento. Estorne o pagamento antes de cancelar.");
        }
        t.setStatus(StatusTitulo.CANCELADO);
        t.setCanceladoEm(LocalDateTime.now());
        return TituloResponse.from(t);
    }

    /**
     * Pagamento, parcial ou total. Recebimento no balcão (dinheiro, PIX ou cartão) entra no caixa;
     * conta paga em dinheiro sai do caixa. Boleto e transferência ficam fora do caixa: são do banco.
     */
    @Transactional
    public TituloResponse baixar(Long id, BaixaRequest request) {
        Titulo t = travar(id);
        if (t.getStatus() != StatusTitulo.ABERTO) {
            throw new BusinessException(t.getStatus() == StatusTitulo.PAGO ? "Esta conta já está paga." : "Esta conta está cancelada.");
        }
        BigDecimal valor = centavos(request.valor());
        BigDecimal juros = centavos(request.juros());
        BigDecimal desconto = centavos(request.desconto());
        if (valor.add(desconto).signum() == 0) {
            throw new BusinessException("Informe o valor pago.");
        }
        if (valor.add(desconto).compareTo(t.getSaldo()) > 0) {
            throw new BusinessException("Passa do saldo da conta, que é " + CaixaResponse.moeda(t.getSaldo()) + ".");
        }
        LocalDate data = request.data() == null ? LocalDate.now() : request.data();
        if (data.isAfter(LocalDate.now())) {
            throw new BusinessException("A data do pagamento não pode ser no futuro.");
        }
        Usuario usuario = usuarioLogado();

        BaixaTitulo baixa = new BaixaTitulo();
        baixa.setTitulo(t);
        baixa.setTipo(TipoBaixa.PAGAMENTO);
        baixa.setData(data);
        baixa.setValor(valor);
        baixa.setJuros(juros);
        baixa.setDesconto(desconto);
        baixa.setMeio(request.meio());
        baixa.setObservacao(Texto.vazioParaNulo(request.observacao()));
        baixa.setUsuario(usuario);

        BigDecimal dinheiro = valor.add(juros);
        if (dinheiro.signum() > 0 && passaPeloCaixa(t.getTipo(), request.meio())) {
            boolean receber = t.getTipo() == TipoTitulo.RECEBER;
            var mov = caixaService.lancar(
                    receber ? TipoMovimentoCaixa.RECEBIMENTO : TipoMovimentoCaixa.PAGAMENTO, request.meio(),
                    receber ? dinheiro : dinheiro.negate(), rotulo(t), t.getVendaId(), t.getId(), usuario,
                    receber ? "Abra o caixa para receber no balcão. Boleto e transferência não passam pelo caixa."
                            : "Abra o caixa para pagar com o dinheiro da gaveta.");
            baixa.setCaixaMovimentoId(mov.getId());
        }
        t.getBaixas().add(baixa);
        abater(t, baixa.getAbatido(), data);
        tituloRepository.saveAndFlush(t);
        return TituloResponse.from(t);
    }

    /** Desfaz um pagamento lançado errado. O que passou pelo caixa volta pelo caixa aberto. */
    @Transactional
    public TituloResponse estornarBaixa(Long id, Long baixaId) {
        Titulo t = travar(id);
        BaixaTitulo baixa = t.getBaixas().stream().filter(b -> b.getId().equals(baixaId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Pagamento", baixaId));
        if (baixa.getEstornadaEm() != null) {
            throw new BusinessException("Este pagamento já foi estornado.");
        }
        if (baixa.getTipo() != TipoBaixa.PAGAMENTO) {
            throw new BusinessException("Abatimento de devolução não se estorna.");
        }
        Usuario usuario = usuarioLogado();
        if (baixa.getCaixaMovimentoId() != null) {
            BigDecimal dinheiro = baixa.getValor().add(baixa.getJuros());
            caixaService.lancar(TipoMovimentoCaixa.ESTORNO, baixa.getMeio(),
                    t.getTipo() == TipoTitulo.RECEBER ? dinheiro.negate() : dinheiro,
                    "Estorno: " + rotulo(t), t.getVendaId(), t.getId(), usuario,
                    "Abra o caixa: o pagamento passou por ele e o estorno também passa.");
        }
        baixa.setEstornadaEm(LocalDateTime.now());
        baixa.setEstornadaPor(usuario);
        t.setValorBaixado(t.getValorBaixado().subtract(baixa.getAbatido()));
        t.setStatus(StatusTitulo.ABERTO);
        t.setQuitadoEm(null);
        return TituloResponse.from(t);
    }

    // ---- vendas ----

    /**
     * Venda a prazo: bloqueia cliente com parcela vencida e, se o cadastro tem limite (zero é sem limite),
     * o que passar dele somando o que já está em aberto.
     */
    @Transactional(readOnly = true)
    public void exigirCredito(Cliente cliente, BigDecimal valorDaVenda) {
        LocalDate vencida = tituloRepository.vencidoMaisAntigo(cliente.getId(), LocalDate.now());
        if (vencida != null) {
            throw new BusinessException("%s tem parcela vencida desde %s. Receba antes de vender a prazo."
                    .formatted(cliente.getNome(), vencida.format(DATA)));
        }
        BigDecimal limite = cliente.getLimiteCredito();
        if (limite != null && limite.signum() > 0) {
            BigDecimal emAberto = tituloRepository.emAbertoDoCliente(cliente.getId());
            if (emAberto.add(valorDaVenda).compareTo(limite) > 0) {
                throw new BusinessException("Passa do limite de crédito de %s: limite %s, em aberto %s, esta venda %s."
                        .formatted(cliente.getNome(), CaixaResponse.moeda(limite), CaixaResponse.moeda(emAberto),
                                CaixaResponse.moeda(valorDaVenda)));
            }
        }
    }

    /** Uma parcela a cada prazoDias, contando do faturamento. O centavo que sobra da divisão vai na primeira. */
    public void gerarDaVenda(Venda venda, Usuario usuario) {
        int n = venda.getParcelas() == null ? 1 : venda.getParcelas();
        BigDecimal parte = venda.getTotal().divide(BigDecimal.valueOf(n), 2, RoundingMode.DOWN);
        BigDecimal primeira = venda.getTotal().subtract(parte.multiply(BigDecimal.valueOf(n - 1)));
        LocalDate hoje = LocalDate.now();
        for (int i = 1; i <= n; i++) {
            BigDecimal valor = i == 1 ? primeira : parte;
            if (valor.signum() <= 0) continue;
            Titulo t = new Titulo();
            t.setTipo(TipoTitulo.RECEBER);
            t.setDescricao("Venda nº " + venda.getNumero());
            t.setCliente(venda.getCliente());
            t.setVendaId(venda.getId());
            t.setParcela(i);
            t.setTotalParcelas(n);
            t.setEmissao(hoje);
            t.setVencimento(hoje.plusDays((long) venda.getPrazoDias() * i));
            t.setValor(valor);
            t.setCriadoPor(usuario);
            tituloRepository.save(t);
        }
    }

    /** Cancelar a NF-e desfaz a venda: as parcelas só caem se ninguém pagou nada. */
    public void exigirParcelasSemPagamento(Long vendaId) {
        boolean pago = tituloRepository.findByVendaIdOrderByParcela(vendaId).stream()
                .flatMap(t -> t.getBaixas().stream())
                .anyMatch(b -> b.getEstornadaEm() == null && b.getTipo() == TipoBaixa.PAGAMENTO);
        if (pago) {
            throw new BusinessException("Esta venda tem parcela recebida. Estorne o recebimento antes de cancelar a NF-e.");
        }
    }

    public void cancelarDaVenda(Long vendaId) {
        exigirParcelasSemPagamento(vendaId);
        for (Titulo t : tituloRepository.daVendaComLock(vendaId)) {
            if (t.getStatus() != StatusTitulo.CANCELADO) {
                t.setStatus(StatusTitulo.CANCELADO);
                t.setCanceladoEm(LocalDateTime.now());
            }
        }
    }

    /**
     * Devolução de venda a prazo: abate das parcelas em aberto, da última para a primeira.
     * Devolve o que não coube (a parte já paga), para voltar ao cliente pelo caixa.
     */
    public BigDecimal abaterDevolucao(Long vendaId, BigDecimal valor, String motivo, Usuario usuario) {
        BigDecimal restante = valor;
        List<Titulo> abertos = tituloRepository.daVendaComLock(vendaId).stream()
                .filter(t -> t.getStatus() == StatusTitulo.ABERTO)
                .sorted(Comparator.comparing(Titulo::getVencimento).reversed())
                .toList();
        for (Titulo t : abertos) {
            if (restante.signum() <= 0) break;
            BigDecimal parte = restante.min(t.getSaldo());
            BaixaTitulo baixa = new BaixaTitulo();
            baixa.setTitulo(t);
            baixa.setTipo(TipoBaixa.DEVOLUCAO);
            baixa.setData(LocalDate.now());
            baixa.setValor(parte);
            baixa.setObservacao(motivo == null ? "Devolução de mercadoria" : "Devolução: " + limitar(motivo, 180));
            baixa.setUsuario(usuario);
            t.getBaixas().add(baixa);
            abater(t, parte, LocalDate.now());
            restante = restante.subtract(parte);
        }
        return restante;
    }

    // ---- compras ----

    /** Uma conta por duplicata da nota. Sem duplicata no XML, uma conta só, vencendo na emissão. */
    public void gerarDaNotaEntrada(NotaEntrada nota, List<NfeLida.Duplicata> duplicatas, Usuario usuario) {
        String descricao = "NF-e %d de %s".formatted(nota.getNumero(), nota.getFornecedor().getRazaoSocial());
        if (duplicatas.isEmpty()) {
            tituloRepository.save(aPagar(nota, limitar(descricao, 200), null, 1, 1, nota.getDataEmissao(), nota.getValorTotal(), usuario));
            return;
        }
        int i = 1;
        for (var d : duplicatas) {
            tituloRepository.save(aPagar(nota, limitar(descricao, 200), d.numero(), i++, duplicatas.size(),
                    d.vencimento(), d.valor(), usuario));
        }
    }

    // ---- apoio ----

    private Titulo aPagar(NotaEntrada nota, String descricao, String documento, int parcela, int total,
                          LocalDate vencimento, BigDecimal valor, Usuario usuario) {
        Titulo t = new Titulo();
        t.setTipo(TipoTitulo.PAGAR);
        t.setDescricao(descricao);
        t.setFornecedor(nota.getFornecedor());
        t.setNotaEntradaId(nota.getId());
        t.setDocumento(documento);
        t.setParcela(parcela);
        t.setTotalParcelas(total);
        t.setEmissao(nota.getDataEmissao());
        t.setVencimento(vencimento);
        t.setValor(valor);
        t.setCriadoPor(usuario);
        return t;
    }

    private void preencher(Titulo t, TituloRequest request) {
        t.setDescricao(request.descricao().trim());
        t.setDocumento(Texto.vazioParaNulo(request.documento()));
        t.setVencimento(request.vencimento());
        t.setValor(centavos(request.valor()));
        if (t.getVendaId() != null || t.getNotaEntradaId() != null) {
            return;
        }
        t.setCliente(request.clienteId() == null ? null : clienteRepository.findById(request.clienteId())
                .orElseThrow(() -> new ResourceNotFoundException("Cliente", request.clienteId())));
        t.setFornecedor(request.fornecedorId() == null ? null : fornecedorRepository.findById(request.fornecedorId())
                .orElseThrow(() -> new ResourceNotFoundException("Fornecedor", request.fornecedorId())));
        if (t.getTipo() == TipoTitulo.RECEBER && t.getFornecedor() != null) {
            throw new BusinessException("Conta a receber é de cliente, não de fornecedor.");
        }
        if (t.getTipo() == TipoTitulo.PAGAR && t.getCliente() != null) {
            throw new BusinessException("Conta a pagar é de fornecedor, não de cliente.");
        }
    }

    private static void abater(Titulo t, BigDecimal abatido, LocalDate data) {
        t.setValorBaixado(t.getValorBaixado().add(abatido));
        if (t.getValorBaixado().compareTo(t.getValor()) >= 0) {
            t.setStatus(StatusTitulo.PAGO);
            t.setQuitadoEm(data);
        }
    }

    private static boolean passaPeloCaixa(TipoTitulo tipo, MeioPagamento meio) {
        if (tipo == TipoTitulo.PAGAR) {
            return meio == MeioPagamento.DINHEIRO;
        }
        return meio != MeioPagamento.BOLETO && meio != MeioPagamento.TRANSFERENCIA;
    }

    private static String rotulo(Titulo t) {
        String parcela = t.getTotalParcelas() > 1 ? " (parcela %d/%d)".formatted(t.getParcela(), t.getTotalParcelas()) : "";
        return limitar(t.getDescricao() + parcela, 200);
    }

    private static BigDecimal centavos(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2) : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static String limitar(String texto, int tamanho) {
        return texto.length() <= tamanho ? texto : texto.substring(0, tamanho);
    }

    private Titulo travar(Long id) {
        return tituloRepository.findByIdComLock(id).orElseThrow(() -> new ResourceNotFoundException("Conta", id));
    }

    private Titulo buscarEntidade(Long id) {
        return tituloRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Conta", id));
    }

    private Usuario usuarioLogado() {
        var email = SecurityContextHolder.getContext().getAuthentication().getName();
        return usuarioRepository.findByEmail(email).orElseThrow();
    }
}
