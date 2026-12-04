package com.almoxarifado.venda.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public record DevolucaoRequest(
        @NotEmpty(message = "Informe o que voltou")
        List<@Valid Item> itens,
        @Size(max = 300)
        String motivo
) {
    public record Item(
            @NotNull Long vendaItemId,
            @NotNull
            @DecimalMin(value = "0.001", message = "Quantidade deve ser maior que zero")
            @Digits(integer = 7, fraction = 3, message = "Quantidade com no máximo 3 casas decimais")
            BigDecimal quantidade
    ) {}
}
