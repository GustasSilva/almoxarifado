package com.almoxarifado.movimentacao.entity;

public enum MotivoMovimentacao {
    COMPRA,
    DEVOLUCAO_FORNECEDOR,
    DEVOLUCAO_CLIENTE,
    TRANSFERENCIA,
    USO_INTERNO,
    AJUSTE_INVENTARIO,
    PERDA,
    VENDA,
    /** NF-e da venda cancelada: o que tinha baixado volta. */
    ESTORNO_VENDA,
    OUTRO
}
