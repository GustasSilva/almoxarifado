package com.almoxarifado.movimentacao.service;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.fornecedor.repository.FornecedorRepository;
import com.almoxarifado.movimentacao.dto.InventarioRequest;
import com.almoxarifado.movimentacao.dto.InventarioResponse;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.dto.MovimentacaoResponse;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.Movimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.repository.MovimentacaoRepository;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MovimentacaoService {

    private final MovimentacaoRepository movimentacaoRepository;
    private final ProdutoRepository produtoRepository;
    private final FornecedorRepository fornecedorRepository;
    private final UsuarioRepository usuarioRepository;

    /** Lançamento manual. Venda e devolução de cliente passam pela venda, que liga o estoque ao pedido. */
    @Transactional
    public MovimentacaoResponse registrar(MovimentacaoRequest request) {
        if (request.motivo() == MotivoMovimentacao.VENDA || request.motivo() == MotivoMovimentacao.DEVOLUCAO_CLIENTE
                || request.motivo() == MotivoMovimentacao.ESTORNO_VENDA) {
            throw new BusinessException("Venda e devolução de cliente se registram na tela de Vendas.");
        }
        if (request.tipo() == TipoMovimentacao.SAIDA) {
            var produto = produtoRepository.findByIdComLock(request.produtoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Produto", request.produtoId()));
            if (produto.getEstoqueReservado().signum() > 0
                    && request.quantidade().compareTo(produto.getEstoqueDisponivel()) > 0) {
                throw new BusinessException("Só %s disponível: %s está reservado para pedidos confirmados."
                        .formatted(produto.getEstoqueDisponivel().max(java.math.BigDecimal.ZERO).stripTrailingZeros().toPlainString(),
                                produto.getEstoqueReservado().stripTrailingZeros().toPlainString()));
            }
        }
        return MovimentacaoResponse.from(movimentar(request, null));
    }

    /**
     * Único ponto que mexe no saldo: trava o produto, confere o saldo, recalcula o custo médio na compra
     * e grava o histórico.
     */
    @Transactional
    public Movimentacao movimentar(MovimentacaoRequest request, Long notaEntradaId) {
        return movimentar(request, notaEntradaId, null);
    }

    @Transactional
    public Movimentacao movimentar(MovimentacaoRequest request, Long notaEntradaId, Long vendaId) {
        var emailLogado = SecurityContextHolder.getContext().getAuthentication().getName();
        return movimentar(request, notaEntradaId, vendaId, usuarioRepository.findByEmail(emailLogado).orElseThrow());
    }

    /** Com o usuário explícito: o worker fiscal não tem ninguém logado e lança em nome de quem pediu a nota. */
    @Transactional
    public Movimentacao movimentar(MovimentacaoRequest request, Long notaEntradaId, Long vendaId, Usuario usuario) {
        var produto = produtoRepository.findByIdComLock(request.produtoId())
                .orElseThrow(() -> new ResourceNotFoundException("Produto", request.produtoId()));

        var estoqueAntes = produto.getEstoqueAtual();

        if (request.tipo() == TipoMovimentacao.SAIDA) {
            if (estoqueAntes.compareTo(request.quantidade()) < 0) {
                throw new BusinessException(
                        "Estoque insuficiente. Disponível: %s, Solicitado: %s"
                                .formatted(estoqueAntes.toPlainString(), request.quantidade().toPlainString())
                );
            }
            produto.setEstoqueAtual(estoqueAntes.subtract(request.quantidade()));
        } else {
            if (request.motivo() == MotivoMovimentacao.COMPRA
                    && request.precoUnitario() != null && request.precoUnitario().signum() > 0) {
                produto.setPrecoCusto(custoMedio(estoqueAntes, produto.getPrecoCusto(),
                        request.quantidade(), request.precoUnitario()));
            }
            produto.setEstoqueAtual(estoqueAntes.add(request.quantidade()));
        }

        var estoqueDepois = produto.getEstoqueAtual();
        produtoRepository.save(produto);

        var movimentacao = Movimentacao.builder()
                .tipo(request.tipo())
                .motivo(request.motivo())
                .produto(produto)
                .quantidade(request.quantidade())
                .precoUnitario(request.precoUnitario())
                .estoqueAntes(estoqueAntes)
                .estoqueDepois(estoqueDepois)
                .usuario(usuario)
                .observacao(request.observacao())
                .numeroDocumento(request.numeroDocumento())
                .notaEntradaId(notaEntradaId)
                .vendaId(vendaId)
                .build();

        if (request.fornecedorId() != null) {
            var fornecedor = fornecedorRepository.findById(request.fornecedorId())
                    .orElseThrow(() -> new ResourceNotFoundException("Fornecedor", request.fornecedorId()));
            movimentacao.setFornecedor(fornecedor);
        }

        return movimentacaoRepository.save(movimentacao);
    }

    /**
     * Custo médio ponderado: o que já está em estoque pesa pelo custo antigo, a compra pelo custo novo.
     * Sem saldo ou sem custo anterior, vale o custo da compra.
     */
    public static BigDecimal custoMedio(BigDecimal saldo, BigDecimal custoAtual,
                                        BigDecimal quantidade, BigDecimal custoEntrada) {
        if (custoAtual == null || saldo.signum() <= 0) {
            return custoEntrada.setScale(4, RoundingMode.HALF_UP);
        }
        return saldo.multiply(custoAtual).add(quantidade.multiply(custoEntrada))
                .divide(saldo.add(quantidade), 4, RoundingMode.HALF_UP);
    }

    /**
     * Inventário: para cada produto contado, lança a diferença entre a contagem e o saldo como ajuste.
     * Produto sem diferença não gera movimentação.
     */
    @Transactional
    public InventarioResponse inventario(InventarioRequest request) {
        var ids = new HashSet<Long>();
        for (var c : request.contagens()) {
            if (!ids.add(c.produtoId())) {
                throw new BusinessException("Produto repetido na contagem (id %d).".formatted(c.produtoId()));
            }
        }
        var observacao = request.observacao() == null || request.observacao().isBlank()
                ? "Contagem de inventário" : request.observacao().trim();
        var feitas = new ArrayList<MovimentacaoResponse>();
        int semDiferenca = 0;
        for (var c : request.contagens()) {
            var produto = produtoRepository.findByIdComLock(c.produtoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Produto", c.produtoId()));
            var diferenca = c.quantidadeContada().subtract(produto.getEstoqueAtual());
            if (diferenca.signum() == 0) {
                semDiferenca++;
                continue;
            }
            var tipo = diferenca.signum() > 0 ? TipoMovimentacao.ENTRADA : TipoMovimentacao.SAIDA;
            feitas.add(MovimentacaoResponse.from(movimentar(new MovimentacaoRequest(
                    tipo, MotivoMovimentacao.AJUSTE_INVENTARIO, produto.getId(), diferenca.abs(),
                    produto.getPrecoCusto(), null, observacao, "Inventário"), null)));
        }
        return new InventarioResponse(feitas.size(), semDiferenca, feitas);
    }

    @Transactional(readOnly = true)
    public MovimentacaoResponse buscarPorId(Long id) {
        return MovimentacaoResponse.from(
                movimentacaoRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Movimentação", id))
        );
    }

    @Transactional(readOnly = true)
    public Page<MovimentacaoResponse> filtrar(Long produtoId,
                                              TipoMovimentacao tipo,
                                              LocalDateTime inicio,
                                              LocalDateTime fim,
                                              Pageable pageable) {
        var dataInicio = inicio != null ? inicio : LocalDateTime.of(2000, 1, 1, 0, 0);
        var dataFim = fim != null ? fim : LocalDateTime.now();
        return movimentacaoRepository.filtrar(produtoId, tipo, dataInicio, dataFim, pageable)
                .map(MovimentacaoResponse::from);
    }

    @Transactional(readOnly = true)
    public List<MovimentacaoResponse> listarRecentes() {
        return movimentacaoRepository.findTop10ByOrderByCriadoEmDesc()
                .stream()
                .map(MovimentacaoResponse::from)
                .toList();
    }
}
