package com.almoxarifado.movimentacao.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record InventarioRequest(
        @NotEmpty(message = "Informe ao menos uma contagem")
        List<@Valid Contagem> contagens,
        @Size(max = 500)
        String observacao
) {
    public record Contagem(
            @NotNull(message = "Produto obrigatório")
            Long produtoId,
            @NotNull(message = "Quantidade contada obrigatória")
            @DecimalMin(value = "0", message = "A contagem não pode ser negativa")
            @Digits(integer = 7, fraction = 3, message = "Contagem com no máximo 3 casas decimais")
            BigDecimal quantidadeContada
    ) {}
}
