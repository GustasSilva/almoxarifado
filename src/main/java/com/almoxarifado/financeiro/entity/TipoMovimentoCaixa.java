package com.almoxarifado.financeiro.entity;

public enum TipoMovimentoCaixa {
    /** Venda à vista. */
    VENDA,
    /** Parcela de venda a prazo recebida. */
    RECEBIMENTO,
    /** Dinheiro devolvido ao cliente. */
    DEVOLUCAO,
    /** Desfaz uma entrada ou saída: NF-e cancelada ou baixa estornada. */
    ESTORNO,
    /** Dinheiro que entra na gaveta sem venda (troco extra). */
    SUPRIMENTO,
    /** Dinheiro que sai da gaveta (depósito, cofre). */
    SANGRIA,
    /** Conta paga com o dinheiro da gaveta. */
    PAGAMENTO
}
