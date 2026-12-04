package com.almoxarifado.venda.dto;

import com.almoxarifado.venda.entity.FormaPagamento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record VendaRequest(
        Long clienteId,
        @NotNull(message = "Forma de pagamento obrigatória")
        FormaPagamento formaPagamento,
        @Min(value = 0, message = "Prazo não pode ser negativo")
        @Max(value = 365, message = "Prazo de no máximo 365 dias")
        Integer prazoDias,
        @DecimalMin(value = "0", message = "Desconto não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "Desconto com no máximo 2 casas decimais")
        BigDecimal desconto,
        LocalDate validoAte,
        @Size(max = 500)
        String observacao,
        @NotEmpty(message = "Inclua ao menos um item")
        List<@Valid Item> itens,
        /** A prazo: uma parcela a cada prazoDias. Vazio é uma só. */
        @Min(value = 1, message = "No mínimo 1 parcela")
        @Max(value = 12, message = "No máximo 12 parcelas")
        Integer parcelas
) {
    public VendaRequest(Long clienteId, FormaPagamento formaPagamento, Integer prazoDias, BigDecimal desconto,
                        LocalDate validoAte, String observacao, List<Item> itens) {
        this(clienteId, formaPagamento, prazoDias, desconto, validoAte, observacao, itens, null);
    }

    public record Item(
            @NotNull(message = "Produto obrigatório")
            Long produtoId,
            @NotNull(message = "Quantidade obrigatória")
            @DecimalMin(value = "0.001", message = "Quantidade deve ser maior que zero")
            @Digits(integer = 7, fraction = 3, message = "Quantidade com no máximo 3 casas decimais")
            BigDecimal quantidade,
            @NotNull(message = "Preço obrigatório")
            @DecimalMin(value = "0", message = "Preço não pode ser negativo")
            @Digits(integer = 11, fraction = 4, message = "Preço com no máximo 4 casas decimais")
            BigDecimal precoUnitario
    ) {}
}
