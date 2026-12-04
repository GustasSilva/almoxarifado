package com.almoxarifado.financeiro.dto;

import com.almoxarifado.financeiro.entity.MeioPagamento;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Pagamento de uma conta: valor abate o saldo; juros só somam no dinheiro; desconto abate sem dinheiro. */
public record BaixaRequest(
        LocalDate data,
        @NotNull(message = "Valor obrigatório")
        @DecimalMin(value = "0", message = "Valor não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais")
        BigDecimal valor,
        @DecimalMin(value = "0", message = "Juros não podem ser negativos")
        @Digits(integer = 13, fraction = 2, message = "Juros com no máximo 2 casas decimais")
        BigDecimal juros,
        @DecimalMin(value = "0", message = "Desconto não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "Desconto com no máximo 2 casas decimais")
        BigDecimal desconto,
        @NotNull(message = "Informe como foi pago")
        MeioPagamento meio,
        @Size(max = 200)
        String observacao
) {}
