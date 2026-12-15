package com.almoxarifado.gestao.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Vendas do período por produto: curva ABC pela receita, margem, giro e cobertura do estoque.
 * A receita é a mesma do painel do MEI: venda faturada, com o desconto rateado, menos as devoluções.
 */
public record AnaliseProdutosResponse(
        LocalDate inicio,
        LocalDate fim,
        /** Primeira venda da loja. Com pouco tempo de venda, os números ainda mudam muito. */
        LocalDate primeiraVenda,
        BigDecimal receita,
        /** Custo e margem só dos produtos com custo conhecido; o resto da receita está em receitaSemCusto. */
        BigDecimal custo,
        BigDecimal margem,
        BigDecimal margemPercentual,
        BigDecimal receitaSemCusto,
        List<ResumoClasse> classes,
        List<Item> produtos,
        List<Parado> parados,
        BigDecimal valorParado
) {
    /** A soma 80% da receita, B vai até 95% e C é o resto. */
    public enum Classe { A, B, C }

    public record ResumoClasse(Classe classe, int produtos, BigDecimal receita, BigDecimal participacao,
                               BigDecimal margemPercentual) {}

    public record Item(
            Long produtoId, String codigo, String nome, String unidade, String categoria,
            Classe classe,
            BigDecimal quantidade, BigDecimal receita,
            BigDecimal participacao, BigDecimal acumulado,
            /** Nulos quando alguma venda saiu sem custo cadastrado. */
            BigDecimal custo, BigDecimal margem, BigDecimal margemPercentual,
            /** Quantidade vendida sobre o estoque médio do período. */
            BigDecimal giro,
            BigDecimal disponivel,
            /** Dias que o disponível dura no ritmo do período. Nulo em período passado. */
            Integer coberturaDias) {}

    /** Tem estoque e não vendeu nada no período. */
    public record Parado(Long produtoId, String codigo, String nome, String unidade, BigDecimal estoque,
                         BigDecimal valorEstoque, LocalDate ultimaVenda, LocalDate ultimaCompra) {}
}
