package com.almoxarifado.dashboard.service;

import com.almoxarifado.dashboard.dto.DashboardResponse;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.repository.ProdutoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final ProdutoRepository produtoRepository;

    @Transactional(readOnly = true)
    public DashboardResponse obter() {
        return new DashboardResponse(montarResumoEstoque(), montarAlertas());
    }

    private DashboardResponse.Estoque montarResumoEstoque() {
        long total = produtoRepository.count();
        long ativos = produtoRepository.countByAtivoTrue();
        long abaixoMinimo = produtoRepository.countAbaixoDoEstoqueMinimo();
        BigDecimal valorTotal = produtoRepository.calcularValorTotalEstoque();
        return new DashboardResponse.Estoque(total, ativos, abaixoMinimo, valorTotal);
    }

    private List<DashboardResponse.AlertaEstoque> montarAlertas() {
        return produtoRepository.findAbaixoDoEstoqueMinimo()
                .stream()
                .map(this::toAlerta)
                .toList();
    }

    private DashboardResponse.AlertaEstoque toAlerta(Produto p) {
        return new DashboardResponse.AlertaEstoque(
                p.getId(), p.getCodigo(), p.getNome(),
                p.getEstoqueAtual(), p.getEstoqueMinimo()
        );
    }
}
