package com.almoxarifado.financeiro.dto;

import com.almoxarifado.financeiro.entity.TipoTitulo;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Conta lançada à mão: despesa (aluguel, DAS, energia) ou valor a receber fora das vendas. */
public record TituloRequest(
        @NotNull(message = "Informe se é a receber ou a pagar")
        TipoTitulo tipo,
        @NotBlank(message = "Descrição obrigatória")
        @Size(max = 200, message = "Descrição de no máximo 200 caracteres")
        String descricao,
        Long clienteId,
        Long fornecedorId,
        @Size(max = 60, message = "Documento de no máximo 60 caracteres")
        String documento,
        @NotNull(message = "Vencimento obrigatório")
        LocalDate vencimento,
        @NotNull(message = "Valor obrigatório")
        @DecimalMin(value = "0.01", message = "Valor deve ser maior que zero")
        @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais")
        BigDecimal valor
) {}
