package com.almoxarifado.venda.service;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.repository.ClienteRepository;
import com.almoxarifado.empresa.service.EmpresaService;
import com.almoxarifado.fiscal.nfe.entity.StatusNotaFiscal;
import com.almoxarifado.fiscal.nfe.repository.NotaFiscalRepository;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.service.MovimentacaoService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.documento.ChaveAcesso;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import com.almoxarifado.venda.dto.*;
import com.almoxarifado.venda.entity.*;
import com.almoxarifado.venda.repository.VendaRepository;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Um fluxo só para balcão e orçamento de obra:
 * ORCAMENTO -> CONFIRMADA (reserva) -> FATURADA (baixa o físico) -> ENTREGUE, ou CANCELADA.
 * O estoque físico baixa uma vez só, no faturamento; a devolução é a única volta.
 */
@Service
@RequiredArgsConstructor
public class VendaService {

    /** Orçamento sem validade informada vale por este prazo. */
    static final int VALIDADE_PADRAO_DIAS = 10;

    private final VendaRepository vendaRepository;
    private final ProdutoRepository produtoRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final MovimentacaoService movimentacaoService;
    private final EmpresaService empresaService;
    private final PdfVendaService pdfService;
    private final NotaFiscalRepository notaFiscalRepository;

    @Transactional(readOnly = true)
    public Page<VendaResumo> listar(StatusVenda status, Pageable pageable) {
        return vendaRepository.listar(status, pageable);
    }

    @Transactional(readOnly = true)
    public VendaResponse buscar(Long id) {
        return VendaResponse.from(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public byte[] pdf(Long id) {
        return pdfService.gerar(buscarEntidade(id), empresaService.emitente());
    }

    @Transactional
    public VendaResponse criarOrcamento(VendaRequest request) {
        Venda venda = new Venda();
        venda.setCriadoPor(usuarioLogado());
        preencher(venda, request);
        // Número só depois das conferências: venda recusada não deixa buraco na sequência
        venda.setNumero(vendaRepository.proximoNumero());
        if (venda.getValidoAte() == null) {
            venda.setValidoAte(LocalDate.now().plusDays(VALIDADE_PADRAO_DIAS));
        }
        return VendaResponse.from(vendaRepository.save(venda));
    }

    @Transactional
    public VendaResponse atualizarOrcamento(Long id, VendaRequest request) {
        Venda venda = travar(id);
        exigir(venda, StatusVenda.ORCAMENTO, "Só o orçamento pode ser alterado. Cancele o pedido e faça outro.");
        exigirSemNfeEmProcessamento(venda);
        venda.getItens().clear();
        vendaRepository.flush();
        preencher(venda, request);
        return VendaResponse.from(venda);
    }

    /** Cliente aceitou: separa o estoque para ele. Ninguém mais vende o que está reservado. */
    @Transactional
    public VendaResponse confirmar(Long id) {
        Venda venda = travar(id);
        exigir(venda, StatusVenda.ORCAMENTO, "Só um orçamento pode ser confirmado.");
        for (var entrada : quantidadesPorProduto(venda).entrySet()) {
            Produto produto = travarProduto(entrada.getKey());
            exigirDisponivel(produto, entrada.getValue());
            produto.setEstoqueReservado(produto.getEstoqueReservado().add(entrada.getValue()));
        }
        venda.setStatus(StatusVenda.CONFIRMADA);
        venda.setConfirmadoEm(LocalDateTime.now());
        return VendaResponse.from(venda);
    }

    /**
     * Fecha a venda e baixa o estoque físico. Sem chave: venda sem nota. Com chave: nota emitida fora do sistema,
     * e a baixa acontece aqui, quando a chave é lançada.
     */
    @Transactional
    public VendaResponse faturar(Long id, FaturamentoRequest request) {
        Venda venda = travar(id);
        exigir(venda, StatusVenda.CONFIRMADA, "Confirme o pedido antes de faturar.");
        exigirSemNfeEmProcessamento(venda);
        definirDocumento(venda, request == null ? null : request.chaveNota());
        fecharFaturamento(venda, usuarioLogado());
        return VendaResponse.from(venda);
    }

    /**
     * NF-e do sistema autorizada: a baixa acontece aqui, uma vez só. Roda no worker fiscal,
     * em nome de quem pediu a nota.
     */
    @Transactional
    public void concluirFaturamentoPorNfe(Long vendaId, String chave, Usuario usuario) {
        Venda venda = travar(vendaId);
        exigir(venda, StatusVenda.CONFIRMADA, "A venda nº " + venda.getNumero() + " não está mais confirmada.");
        venda.setDocumento(DocumentoVenda.NOTA_SISTEMA);
        venda.setChaveNota(chave);
        fecharFaturamento(venda, usuario);
    }

    /**
     * NF-e da venda cancelada na SEFAZ: o estoque volta e o pedido fica confirmado de novo, com a reserva.
     * Daí dá para emitir outra nota ou cancelar o pedido.
     */
    @Transactional
    public void estornarFaturamentoPorNfe(Long vendaId, Usuario usuario) {
        Venda venda = travar(vendaId);
        exigirSemDevolucao(venda);
        for (VendaItem item : venda.getItens()) {
            movimentacaoService.movimentar(new MovimentacaoRequest(
                    TipoMovimentacao.ENTRADA, MotivoMovimentacao.ESTORNO_VENDA, item.getProduto().getId(),
                    item.getQuantidade(), item.getPrecoUnitario(), null, "NF-e cancelada", documento(venda)),
                    null, venda.getId(), usuario);
        }
        for (var entrada : quantidadesPorProduto(venda).entrySet()) {
            Produto produto = travarProduto(entrada.getKey());
            produto.setEstoqueReservado(produto.getEstoqueReservado().add(entrada.getValue()));
        }
        venda.setStatus(StatusVenda.CONFIRMADA);
        venda.setDocumento(null);
        venda.setChaveNota(null);
        venda.setFaturadoEm(null);
        venda.setEntregueEm(null);
    }

    /** Cancelar a NF-e desfaz a venda inteira: não dá se parte já voltou como devolução. */
    public void exigirSemDevolucao(Venda venda) {
        if (venda.getItens().stream().anyMatch(i -> i.getQuantidadeDevolvida().signum() > 0)) {
            throw new BusinessException("Esta venda já tem devolução registrada. Use a NF-e de devolução em vez do cancelamento.");
        }
    }

    private void fecharFaturamento(Venda venda, Usuario usuario) {
        for (var entrada : quantidadesPorProduto(venda).entrySet()) {
            Produto produto = travarProduto(entrada.getKey());
            produto.setEstoqueReservado(produto.getEstoqueReservado().subtract(entrada.getValue()).max(BigDecimal.ZERO));
        }
        baixarEstoque(venda, usuario);
        venda.setStatus(StatusVenda.FATURADA);
        venda.setFaturadoEm(LocalDateTime.now());
    }

    /** Venda rápida: nasce faturada e entregue, sem passar por reserva. */
    @Transactional
    public VendaResponse venderNoBalcao(BalcaoRequest request) {
        Venda venda = new Venda();
        venda.setCriadoPor(usuarioLogado());
        venda.setBalcao(true);
        preencher(venda, request.venda());
        venda.setValidoAte(null);
        definirDocumento(venda, request.chaveNota());
        for (var entrada : quantidadesPorProduto(venda).entrySet()) {
            exigirDisponivel(travarProduto(entrada.getKey()), entrada.getValue());
        }
        venda.setNumero(vendaRepository.proximoNumero());
        vendaRepository.save(venda);
        baixarEstoque(venda, usuarioLogado());
        var agora = LocalDateTime.now();
        venda.setStatus(StatusVenda.ENTREGUE);
        venda.setFaturadoEm(agora);
        venda.setEntregueEm(agora);
        return VendaResponse.from(venda);
    }

    @Transactional
    public VendaResponse entregar(Long id) {
        Venda venda = travar(id);
        exigir(venda, StatusVenda.FATURADA, "Só uma venda faturada pode ser entregue.");
        venda.setStatus(StatusVenda.ENTREGUE);
        venda.setEntregueEm(LocalDateTime.now());
        return VendaResponse.from(venda);
    }

    /** A nota de uma venda já faturada sem nota, emitida depois (o cliente pediu no balcão). Não mexe no estoque. */
    @Transactional
    public VendaResponse informarNota(Long id, FaturamentoRequest request) {
        Venda venda = travar(id);
        if (venda.getStatus() != StatusVenda.FATURADA && venda.getStatus() != StatusVenda.ENTREGUE) {
            throw new BusinessException("A chave da nota se informa no faturamento.");
        }
        if (venda.getDocumento() != DocumentoVenda.SEM_NOTA) {
            throw new BusinessException("Esta venda já tem a nota " + venda.getChaveNota() + ".");
        }
        if (request == null || Texto.vazioParaNulo(request.chaveNota()) == null) {
            throw new BusinessException("Informe a chave da nota.");
        }
        definirDocumento(venda, request.chaveNota());
        return VendaResponse.from(venda);
    }

    /** Orçamento some; pedido confirmado devolve a reserva. Depois de faturada, só devolução. */
    @Transactional
    public VendaResponse cancelar(Long id) {
        Venda venda = travar(id);
        exigirSemNfeEmProcessamento(venda);
        switch (venda.getStatus()) {
            case ORCAMENTO -> { }
            case CONFIRMADA -> {
                for (var entrada : quantidadesPorProduto(venda).entrySet()) {
                    Produto produto = travarProduto(entrada.getKey());
                    produto.setEstoqueReservado(produto.getEstoqueReservado().subtract(entrada.getValue()).max(BigDecimal.ZERO));
                }
            }
            case CANCELADA -> throw new BusinessException("Esta venda já está cancelada.");
            default -> throw new BusinessException(venda.getDocumento() == DocumentoVenda.NOTA_SISTEMA
                    ? "Venda com NF-e: cancele a NF-e (até 24 horas) ou registre a devolução."
                    : "Venda faturada não se cancela: registre a devolução do que voltou.");
        }
        venda.setStatus(StatusVenda.CANCELADA);
        venda.setCanceladoEm(LocalDateTime.now());
        return VendaResponse.from(venda);
    }

    /** O cliente trouxe de volta: o item volta para o estoque físico. */
    @Transactional
    public VendaResponse devolver(Long id, DevolucaoRequest request) {
        Venda venda = travar(id);
        exigirSemNfeEmProcessamento(venda);
        registrarDevolucao(venda, conferirDevolucao(venda, request.itens()), Texto.vazioParaNulo(request.motivo()),
                usuarioLogado());
        return VendaResponse.from(venda);
    }

    /** NF-e de devolução autorizada: o que ela leva volta ao estoque. Roda no worker fiscal. */
    @Transactional
    public void registrarDevolucaoPorNfe(Long vendaId, Map<Long, BigDecimal> itens, String motivo, Usuario usuario) {
        registrarDevolucao(travar(vendaId), itens, motivo, usuario);
    }

    /** Confere o pedido de devolução: devolve, por id do item da venda, quanto volta. */
    public Map<Long, BigDecimal> conferirDevolucao(Venda venda, List<DevolucaoRequest.Item> pedidos) {
        if (venda.getStatus() != StatusVenda.FATURADA && venda.getStatus() != StatusVenda.ENTREGUE) {
            throw new BusinessException("Só volta para o estoque o que foi faturado.");
        }
        Map<Long, VendaItem> itens = new HashMap<>();
        venda.getItens().forEach(i -> itens.put(i.getId(), i));
        Map<Long, BigDecimal> conferidos = new LinkedHashMap<>();
        for (var pedido : pedidos) {
            VendaItem item = itens.get(pedido.vendaItemId());
            if (item == null) {
                throw new BusinessException("O item " + pedido.vendaItemId() + " não é desta venda.");
            }
            if (conferidos.containsKey(item.getId())) {
                throw new BusinessException("Item repetido na devolução: " + item.getProduto().getNome() + ".");
            }
            BigDecimal restante = item.getQuantidade().subtract(item.getQuantidadeDevolvida());
            if (pedido.quantidade().compareTo(restante) > 0) {
                throw new BusinessException("De %s só falta devolver %s.".formatted(
                        item.getProduto().getNome(), restante.stripTrailingZeros().toPlainString()));
            }
            conferidos.put(item.getId(), pedido.quantidade());
        }
        return conferidos;
    }

    private void registrarDevolucao(Venda venda, Map<Long, BigDecimal> devolvidos, String motivo, Usuario usuario) {
        for (VendaItem item : venda.getItens()) {
            BigDecimal quantidade = devolvidos.get(item.getId());
            if (quantidade == null) continue;
            movimentacaoService.movimentar(new MovimentacaoRequest(
                    TipoMovimentacao.ENTRADA, MotivoMovimentacao.DEVOLUCAO_CLIENTE, item.getProduto().getId(),
                    quantidade, item.getPrecoUnitario(), null, motivo, documento(venda)), null, venda.getId(), usuario);
            item.setQuantidadeDevolvida(item.getQuantidadeDevolvida().add(quantidade));
        }
    }

    // ---- regras internas ----

    private void preencher(Venda venda, VendaRequest request) {
        Cliente cliente = null;
        if (request.clienteId() != null) {
            cliente = clienteRepository.findById(request.clienteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cliente", request.clienteId()));
            if (!Boolean.TRUE.equals(cliente.getAtivo())) {
                throw new BusinessException("O cliente " + cliente.getNome() + " está inativo.");
            }
        }
        venda.setCliente(cliente);
        venda.setFormaPagamento(request.formaPagamento());
        venda.setPrazoDias(prazo(request, cliente));
        venda.setObservacao(Texto.vazioParaNulo(request.observacao()));
        venda.setValidoAte(request.validoAte());

        BigDecimal subtotal = BigDecimal.ZERO;
        int ordem = 1;
        for (var pedido : request.itens()) {
            Produto produto = produtoRepository.findById(pedido.produtoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Produto", pedido.produtoId()));
            if (!Boolean.TRUE.equals(produto.getAtivo())) {
                throw new BusinessException("O produto " + produto.getNome() + " está inativo.");
            }
            VendaItem item = new VendaItem();
            item.setVenda(venda);
            item.setOrdem(ordem++);
            item.setProduto(produto);
            item.setQuantidade(pedido.quantidade());
            item.setPrecoUnitario(pedido.precoUnitario());
            item.setValorTotal(pedido.quantidade().multiply(pedido.precoUnitario()).setScale(2, RoundingMode.HALF_UP));
            venda.getItens().add(item);
            subtotal = subtotal.add(item.getValorTotal());
        }
        BigDecimal desconto = request.desconto() == null ? BigDecimal.ZERO : request.desconto().setScale(2, RoundingMode.HALF_UP);
        if (desconto.compareTo(subtotal) > 0) {
            throw new BusinessException("O desconto é maior que o valor dos itens.");
        }
        venda.setSubtotal(subtotal);
        venda.setDesconto(desconto);
        venda.setTotal(subtotal.subtract(desconto));
    }

    /** A prazo só para cliente cadastrado; sem prazo informado, vale o do cadastro. */
    private static Integer prazo(VendaRequest request, Cliente cliente) {
        if (request.formaPagamento() != FormaPagamento.PRAZO) {
            return null;
        }
        if (cliente == null) {
            throw new BusinessException("Venda a prazo só para cliente cadastrado.");
        }
        Integer dias = request.prazoDias() != null ? request.prazoDias() : cliente.getPrazoDias();
        if (dias == null || dias <= 0) {
            throw new BusinessException("Informe o prazo em dias. O cadastro de " + cliente.getNome() + " não tem prazo.");
        }
        return dias;
    }

    /**
     * MEI: venda a pessoa física pode sair sem nota (a DASN-Simei vale como documento, Res. CGSN 195/2026).
     * Para quem tem CNPJ, a nota é obrigatória.
     */
    private void definirDocumento(Venda venda, String chaveInformada) {
        String chave = ChaveAcesso.normalizar(chaveInformada);
        if (chave == null) {
            var cliente = venda.getCliente();
            if (cliente != null && cliente.getCpfCnpj() != null && cliente.getCpfCnpj().length() == 14) {
                throw new BusinessException("Venda para CNPJ precisa de nota. Emita a nota e informe a chave.");
            }
            venda.setDocumento(DocumentoVenda.SEM_NOTA);
            venda.setChaveNota(null);
            return;
        }
        if (!ChaveAcesso.valida(chave)) {
            throw new BusinessException("Chave de acesso inválida. Confira os 44 caracteres no DANFE.");
        }
        String modelo = ChaveAcesso.modelo(chave);
        if (!"55".equals(modelo) && !"65".equals(modelo)) {
            throw new BusinessException("A chave não é de NF-e nem de NFC-e.");
        }
        if (!ChaveAcesso.cnpjEmitente(chave).equals(empresaService.emitente().getCnpj())) {
            throw new BusinessException("Esta nota não foi emitida pela loja: o CNPJ da chave é outro.");
        }
        vendaRepository.findByChaveNota(chave)
                .filter(outra -> !outra.getId().equals(venda.getId()))
                .ifPresent(outra -> {
                    throw new BusinessException("Esta nota já está na venda nº " + outra.getNumero() + ".");
                });
        venda.setDocumento(DocumentoVenda.NOTA_EXTERNA);
        venda.setChaveNota(chave);
    }

    /** A única baixa do estoque físico da venda. Guarda o custo do momento para a margem. */
    private void baixarEstoque(Venda venda, Usuario usuario) {
        String documento = documento(venda);
        for (VendaItem item : venda.getItens()) {
            var mov = movimentacaoService.movimentar(new MovimentacaoRequest(
                    TipoMovimentacao.SAIDA, MotivoMovimentacao.VENDA, item.getProduto().getId(),
                    item.getQuantidade(), item.getPrecoUnitario(), null, null, documento), null, venda.getId(), usuario);
            item.setCustoUnitario(mov.getProduto().getPrecoCusto());
        }
    }

    private void exigirDisponivel(Produto produto, BigDecimal quantidade) {
        BigDecimal disponivel = produto.getEstoqueDisponivel();
        if (quantidade.compareTo(disponivel) > 0) {
            String reservado = produto.getEstoqueReservado().signum() > 0
                    ? " (" + numero(produto.getEstoqueReservado()) + " reservado para outros pedidos)" : "";
            throw new BusinessException("Estoque insuficiente de %s: pedido %s, disponível %s%s.".formatted(
                    produto.getNome(), numero(quantidade), numero(disponivel.max(BigDecimal.ZERO)), reservado));
        }
    }

    /** Soma por produto e em ordem de id: travas sempre na mesma ordem, sem impasse entre duas vendas. */
    private static Map<Long, BigDecimal> quantidadesPorProduto(Venda venda) {
        Map<Long, BigDecimal> total = new TreeMap<>();
        for (VendaItem item : venda.getItens()) {
            total.merge(item.getProduto().getId(), item.getQuantidade(), BigDecimal::add);
        }
        return total;
    }

    private Produto travarProduto(Long id) {
        return produtoRepository.findByIdComLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id));
    }

    private static String documento(Venda venda) {
        return "Venda " + venda.getNumero();
    }

    private static String numero(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private void exigirSemNfeEmProcessamento(Venda venda) {
        if (notaFiscalRepository.existsByVendaIdAndStatus(venda.getId(), StatusNotaFiscal.PROCESSANDO)) {
            throw new BusinessException("A NF-e desta venda está em processamento. Aguarde a resposta da SEFAZ.");
        }
    }

    private static void exigir(Venda venda, StatusVenda status, String mensagem) {
        if (venda.getStatus() != status) {
            throw new BusinessException(mensagem);
        }
    }

    public Venda travar(Long id) {
        return vendaRepository.findByIdComLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venda", id));
    }

    private Venda buscarEntidade(Long id) {
        return vendaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venda", id));
    }

    private Usuario usuarioLogado() {
        var email = SecurityContextHolder.getContext().getAuthentication().getName();
        return usuarioRepository.findByEmail(email).orElseThrow();
    }
}
