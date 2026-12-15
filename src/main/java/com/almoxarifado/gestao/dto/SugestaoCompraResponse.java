package com.almoxarifado.gestao.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** O que comprar para repor o estoque mínimo e atender as vendas dos próximos dias. */
public record SugestaoCompraResponse(
        int dias,
        BigDecimal custoEstimado,
        /** Itens sem preço de compra conhecido, fora do custo estimado. */
        int itensSemPreco,
        List<Item> itens,
        /** Ainda acima do mínimo, mas não chegam ao fim do prazo no ritmo de venda. Fora do custo estimado. */
        List<Item> acabamAntes
) {
    /** ACABOU: sem estoque mínimo cadastrado, mas vendeu nos últimos 90 dias e zerou. */
    public enum Motivo { ABAIXO_DO_MINIMO, ACABOU, ACABA_ANTES }

    public record Item(
            Long produtoId, String codigo, String nome, String unidade,
            Motivo motivo,
            BigDecimal disponivel, BigDecimal minimo,
            /** Média por dia nos últimos 90 dias, sem as devoluções. */
            BigDecimal vendaPorDia,
            /** Dias que o disponível dura nesse ritmo. Nulo se não vendeu. */
            Integer coberturaDias,
            /** Na unidade de estoque, já arredondada para a embalagem de compra. */
            BigDecimal quantidade,
            String unidadeCompra, BigDecimal quantidadeCompra,
            Long fornecedorId, String fornecedorNome,
            BigDecimal ultimoPreco, LocalDate ultimaCompra,
            BigDecimal custoEstimado) {}
}
