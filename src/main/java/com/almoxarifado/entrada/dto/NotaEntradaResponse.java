package com.almoxarifado.entrada.dto;

import com.almoxarifado.entrada.entity.NotaEntrada;
import com.almoxarifado.entrada.entity.NotaEntradaItem;
import com.almoxarifado.entrada.entity.StatusNotaEntrada;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record NotaEntradaResponse(
        Long id,
        String chave,
        Integer numero,
        Integer serie,
        LocalDate dataEmissao,
        FornecedorResumo fornecedor,
        BigDecimal valorProdutos,
        BigDecimal valorTotal,
        StatusNotaEntrada status,
        String importadaPor,
        LocalDateTime criadoEm,
        String lancadaPor,
        LocalDateTime lancadaEm,
        List<Item> itens
) {
    public record FornecedorResumo(Long id, String razaoSocial, String cnpj) {}

    public record ProdutoResumo(Long id, String codigo, String nome, String unidadeMedida,
                                String unidadeCompra, BigDecimal fatorConversao) {}

    public record Item(
            Long id,
            Integer numero,
            String codigoFornecedor,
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
            BigDecimal custoTotal,
            ProdutoResumo produto,
            BigDecimal fator
    ) {
        static Item from(NotaEntradaItem i) {
            var p = i.getProduto();
            return new Item(i.getId(), i.getNumeroItem(), i.getCodigoFornecedor(), i.getDescricao(), i.getNcm(),
                    i.getCest(), i.getGtin(), i.getCfop(), i.getOrigem(), i.getUnidade(), i.getQuantidade(),
                    i.getValorUnitario(), i.getValorProdutos(), i.getCustoTotal(),
                    p == null ? null : new ProdutoResumo(p.getId(), p.getCodigo(), p.getNome(),
                            p.getUnidadeMedida().name(), p.getUnidadeCompra().name(), p.getFatorConversao()),
                    i.getFator());
        }
    }

    public static NotaEntradaResponse from(NotaEntrada n) {
        var f = n.getFornecedor();
        return new NotaEntradaResponse(
                n.getId(), n.getChave(), n.getNumero(), n.getSerie(), n.getDataEmissao(),
                new FornecedorResumo(f.getId(), f.getRazaoSocial(), f.getCnpj()),
                n.getValorProdutos(), n.getValorTotal(), n.getStatus(),
                n.getImportadaPor().getNome(), n.getCriadoEm(),
                n.getLancadaPor() == null ? null : n.getLancadaPor().getNome(), n.getLancadaEm(),
                n.getItens().stream().map(Item::from).toList());
    }
}
