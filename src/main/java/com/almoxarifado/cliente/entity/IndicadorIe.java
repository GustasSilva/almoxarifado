package com.almoxarifado.cliente.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum IndicadorIe {
    CONTRIBUINTE(1),
    ISENTO(2),
    NAO_CONTRIBUINTE(9);

    /** Código indIEDest da NF-e. */
    private final int codigo;
}
