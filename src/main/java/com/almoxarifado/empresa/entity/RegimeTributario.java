package com.almoxarifado.empresa.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum RegimeTributario {
    SIMPLES_NACIONAL(1),
    SIMPLES_EXCESSO(2),
    REGIME_NORMAL(3),
    MEI(4);

    /** Código CRT da NF-e. */
    private final int crt;
}
