package com.almoxarifado.fiscal.nfe.entity;

public enum AmbienteFiscal {
    PRODUCAO,
    /** Ambiente de teste da SEFAZ: a nota não tem valor fiscal. */
    HOMOLOGACAO,
    /** Simulador interno, sem SEFAZ. Só para teste. */
    SIMULACAO
}
