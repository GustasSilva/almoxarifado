package com.almoxarifado.dashboard.dto;

import com.almoxarifado.venda.entity.FormaPagamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Vendas para os gráficos do início. Receita é a mesma do painel do MEI: venda faturada menos devoluções. */
public record VendasPeriodoResponse(
        Periodo periodo,
        LocalDate inicio,
        LocalDate fim,
        BigDecimal receita,
        long vendas,
        /** Receita por venda. Nulo sem venda no período. */
        BigDecimal valorMedio,
        /** Mesmo tempo logo antes, até esta hora do dia. Nulo se a loja ainda não vendia quando ele começou. */
        BigDecimal receitaAnterior,
        BigDecimal receitaHoje,
        long vendasHoje,
        /** Um ponto por dia ou por mês, também os sem venda. */
        List<Ponto> serie,
        /** Todas as formas, na ordem do cadastro. A devolução desconta da forma usada na venda. */
        List<Forma> formas,
        List<MaisVendido> maisVendidos
) {
    public enum Periodo { DIAS_7, DIAS_30, MESES_12 }

    public record Ponto(LocalDate inicio, BigDecimal receita, long vendas) {}

    public record Forma(FormaPagamento forma, BigDecimal receita) {}

    public record MaisVendido(Long produtoId, String nome, String unidade, BigDecimal quantidade, BigDecimal receita) {}
}
