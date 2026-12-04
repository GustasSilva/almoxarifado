package com.almoxarifado.fiscal.nfe.entity;

public enum StatusNotaFiscal {
    /** Na fila ou na SEFAZ: ainda não tem resposta. */
    PROCESSANDO,
    AUTORIZADA,
    /** Recusada: nada mudou, corrija e emita de novo. */
    REJEITADA,
    CANCELADA
}
