package com.almoxarifado.venda.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record BalcaoRequest(
        @NotNull @Valid VendaRequest venda,
        String chaveNota
) {}
