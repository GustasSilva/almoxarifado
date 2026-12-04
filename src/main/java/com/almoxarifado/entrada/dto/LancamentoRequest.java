package com.almoxarifado.entrada.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/** Conferência: cada item da nota ligado a um produto da loja, com o fator de conversão. */
public record LancamentoRequest(
        @NotEmpty(message = "Informe os itens")
        List<@Valid Item> itens
) {
    public record Item(
            @NotNull(message = "Item obrigatório")
            Long itemId,
            @NotNull(message = "Escolha o produto de cada item")
            Long produtoId,
            @NotNull(message = "Fator obrigatório")
            @DecimalMin(value = "0.0001", message = "Fator deve ser maior que zero")
            @Digits(integer = 8, fraction = 4, message = "Fator deve ter no máximo 4 casas decimais")
            BigDecimal fator
    ) {}
}
