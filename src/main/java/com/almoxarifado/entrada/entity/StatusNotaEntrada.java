package com.almoxarifado.entrada.entity;

public enum StatusNotaEntrada {
    /** Importada, esperando a conferência dos itens. Ainda não mexeu no estoque. */
    PENDENTE,
    /** Itens conferidos e estoque atualizado. */
    LANCADA
}
