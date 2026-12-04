package com.almoxarifado.venda.entity;

public enum FormaPagamento {
    DINHEIRO,
    PIX,
    DEBITO,
    CREDITO,
    /** Fiado: só para cliente cadastrado. */
    PRAZO
}
