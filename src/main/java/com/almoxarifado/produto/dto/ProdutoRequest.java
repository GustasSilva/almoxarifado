package com.almoxarifado.produto.dto;

import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.documento.Gtin;
import com.almoxarifado.shared.documento.Texto;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ProdutoRequest(
        @NotBlank(message = "Código obrigatório")
        @Size(max = 50, message = "Código deve ter no máximo 50 caracteres")
        String codigo,

        @NotBlank(message = "Nome obrigatório")
        @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
        String nome,

        @Size(max = 500, message = "Descrição deve ter no máximo 500 caracteres")
        String descricao,

        Long categoriaId,

        @NotNull(message = "Unidade de medida obrigatória")
        UnidadeMedida unidadeMedida,

        @NotNull(message = "Estoque mínimo obrigatório")
        @DecimalMin(value = "0", message = "Estoque mínimo não pode ser negativo")
        BigDecimal estoqueMinimo,

        @DecimalMin(value = "0", message = "Preço de custo não pode ser negativo")
        @Digits(integer = 11, fraction = 4, message = "Preço de custo deve ter no máximo 4 casas decimais")
        BigDecimal precoCusto,

        @DecimalMin(value = "0", message = "Preço de venda não pode ser negativo")
        @Digits(integer = 11, fraction = 4, message = "Preço de venda deve ter no máximo 4 casas decimais")
        BigDecimal precoVenda,

        UnidadeMedida unidadeCompra,

        @DecimalMin(value = "0.0001", message = "Fator de conversão deve ser maior que zero")
        @Digits(integer = 8, fraction = 4, message = "Fator de conversão deve ter no máximo 4 casas decimais")
        BigDecimal fatorConversao,

        @Pattern(regexp = "\\d{8}", message = "NCM deve ter 8 dígitos")
        String ncm,

        @Pattern(regexp = "\\d{7}", message = "CEST deve ter 7 dígitos")
        String cest,

        @Min(value = 0, message = "Origem deve ser de 0 a 8")
        @Max(value = 8, message = "Origem deve ser de 0 a 8")
        Integer origem,

        @Gtin
        String gtin,

        Boolean sujeitoSt,

        @DecimalMin(value = "0", message = "Peso não pode ser negativo")
        @Digits(integer = 6, fraction = 4, message = "Peso deve ter no máximo 4 casas decimais")
        BigDecimal pesoKg
) {
    public ProdutoRequest {
        descricao = Texto.vazioParaNulo(descricao);
        unidadeCompra = unidadeCompra != null ? unidadeCompra : unidadeMedida;
        fatorConversao = fatorConversao != null ? fatorConversao : BigDecimal.ONE;
        ncm = Documento.normalizar(ncm);
        cest = Documento.normalizar(cest);
        origem = origem != null ? origem : 0;
        gtin = Documento.normalizar(gtin);
        sujeitoSt = sujeitoSt != null && sujeitoSt;
    }
}
