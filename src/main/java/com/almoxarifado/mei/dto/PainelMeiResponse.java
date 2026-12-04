package com.almoxarifado.mei.dto;

import com.almoxarifado.empresa.entity.RegimeTributario;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Receita do ano contra o teto do MEI e compras contra a receita.
 * Receita bruta: vendas faturadas menos devoluções, já com o desconto dado na venda.
 */
public record PainelMeiResponse(
        int ano,
        RegimeTributario regime,
        LocalDate inicioAtividade,
        /** Ano de abertura: o teto é proporcional aos meses, contando o mês de abertura inteiro. */
        boolean anoDeInicio,
        int mesInicial,
        int meses,
        BigDecimal limiteAnual,
        String fonteLimite,
        /** O ano não está na tabela: vale o teto do último ano conhecido. */
        boolean limiteDeOutroAno,
        BigDecimal limite,
        BigDecimal receita,
        BigDecimal percentual,
        Faixa faixa,
        BigDecimal restante,
        /** Só no ano corrente: média mensal até aqui vezes os meses do ano. */
        BigDecimal projecao,
        BigDecimal compras,
        BigDecimal percentualCompras,
        /** A regra dos 80% não vale no ano de início de atividade. */
        boolean regraComprasVale,
        FaixaCompras faixaCompras,
        List<Mes> mensal
) {
    /** 70, 90, 100 e 120% do teto. */
    public enum Faixa { NORMAL, ATENCAO, PERTO, PASSOU, PASSOU_MUITO }

    /** Compras acima de 80% da receita podem excluir do Simples. Alerta a partir de 70%. */
    public enum FaixaCompras { NORMAL, ATENCAO, PASSOU }

    /** Receita do mês já sem as devoluções, separada pelo documento da venda. */
    public record Mes(int mes, BigDecimal semDocumento, BigDecimal comDocumento, BigDecimal devolucoes,
                      BigDecimal receita, BigDecimal compras) {}
}
