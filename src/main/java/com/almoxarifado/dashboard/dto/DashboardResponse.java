package com.almoxarifado.dashboard.dto;

import java.math.BigDecimal;
import java.util.List;

public record DashboardResponse(
        Estoque estoque,
        List<AlertaEstoque> alertasEstoqueMinimo
) {
    public record Estoque(
            long totalProdutos,
            long produtosAtivos,
            long produtosAbaixoDoMinimo,
            BigDecimal valorTotalEmEstoque
    ) {}

    public record AlertaEstoque(
            Long id,
            String codigo,
            String nome,
            BigDecimal estoqueAtual,
            BigDecimal estoqueMinimo
    ) {}
}
