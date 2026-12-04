package com.almoxarifado.entrada.xml;

import com.almoxarifado.shared.endereco.Endereco;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** O que interessa de uma NF-e de compra, já conferido pelo {@link LeitorNfe}. */
public record NfeLida(
        String chave,
        int numero,
        int serie,
        LocalDate dataEmissao,
        Emitente emitente,
        String cnpjDestinatario,
        BigDecimal valorProdutos,
        BigDecimal valorTotal,
        List<Item> itens,
        /** Parcelas de cobrança (grupo cobr/dup). Vazio quando a nota não traz. */
        List<Duplicata> duplicatas
) {
    public record Duplicata(String numero, LocalDate vencimento, BigDecimal valor) {}

    public record Emitente(String cnpj, String razaoSocial, String inscricaoEstadual, String telefone, Endereco endereco) {}

    public record Item(
            int numero,
            String codigo,
            String descricao,
            String ncm,
            String cest,
            String gtin,
            String cfop,
            Integer origem,
            String unidade,
            BigDecimal quantidade,
            BigDecimal valorUnitario,
            BigDecimal valorProdutos,
            BigDecimal custoTotal
    ) {}
}
