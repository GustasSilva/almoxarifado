package com.almoxarifado.venda.entity;

public enum StatusVenda {
    /** Proposta ao cliente. Não mexe no estoque. */
    ORCAMENTO,
    /** Cliente aceitou: o estoque fica reservado. */
    CONFIRMADA,
    /** Venda fechada: o estoque físico baixa aqui, uma vez só. */
    FATURADA,
    ENTREGUE,
    CANCELADA
}
