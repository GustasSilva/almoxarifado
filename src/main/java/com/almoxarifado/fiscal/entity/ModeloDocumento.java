package com.almoxarifado.fiscal.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ModeloDocumento {
    NFE(55),
    NFCE(65);

    private final int codigo;
}
