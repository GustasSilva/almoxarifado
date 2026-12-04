package com.almoxarifado.financeiro.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public final class CaixaRequests {

    private CaixaRequests() {}

    public record Abertura(
            @NotNull(message = "Informe o troco inicial (pode ser zero)")
            @DecimalMin(value = "0", message = "O troco não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "No máximo 2 casas decimais")
            BigDecimal valorInicial) {}

    public record Movimento(
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "No máximo 2 casas decimais")
            BigDecimal valor,
            @Size(max = 200, message = "No máximo 200 caracteres")
            String descricao) {}

    public record Fechamento(
            @NotNull(message = "Informe o dinheiro contado na gaveta")
            @DecimalMin(value = "0", message = "O valor não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "No máximo 2 casas decimais")
            BigDecimal valorContado,
            @Size(max = 300, message = "No máximo 300 caracteres")
            String observacao) {}

    /** Resposta de "qual o caixa agora": nulo quando está fechado. */
    public record Atual(CaixaResponse caixa) {}
}
