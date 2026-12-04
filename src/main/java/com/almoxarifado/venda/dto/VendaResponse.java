package com.almoxarifado.venda.dto;

import com.almoxarifado.venda.entity.DocumentoVenda;
import com.almoxarifado.venda.entity.FormaPagamento;
import com.almoxarifado.venda.entity.StatusVenda;
import com.almoxarifado.venda.entity.Venda;
import com.almoxarifado.venda.entity.VendaItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record VendaResponse(
        Long id,
        Long numero,
        StatusVenda status,
        Boolean balcao,
        ClienteResumo cliente,
        FormaPagamento formaPagamento,
        Integer prazoDias,
        Integer parcelas,
        BigDecimal subtotal,
        BigDecimal desconto,
        BigDecimal total,
        BigDecimal valorDevolvido,
        LocalDate validoAte,
        String observacao,
        DocumentoVenda documento,
        String chaveNota,
        String criadoPor,
        LocalDateTime criadoEm,
        LocalDateTime confirmadoEm,
        LocalDateTime faturadoEm,
        LocalDateTime entregueEm,
        LocalDateTime canceladoEm,
        List<Item> itens
) {
    public record ClienteResumo(Long id, String nome, String cpfCnpj) {}

    public record ProdutoResumo(Long id, String codigo, String nome, String unidadeMedida, String gtin) {}

    public record Item(Long id, ProdutoResumo produto, BigDecimal quantidade, BigDecimal precoUnitario,
                       BigDecimal valorTotal, BigDecimal quantidadeDevolvida) {
        static Item from(VendaItem i) {
            var p = i.getProduto();
            return new Item(i.getId(),
                    new ProdutoResumo(p.getId(), p.getCodigo(), p.getNome(), p.getUnidadeMedida().name(), p.getGtin()),
                    i.getQuantidade(), i.getPrecoUnitario(), i.getValorTotal(), i.getQuantidadeDevolvida());
        }
    }

    public static VendaResponse from(Venda v) {
        var c = v.getCliente();
        return new VendaResponse(
                v.getId(), v.getNumero(), v.getStatus(), v.getBalcao(),
                c == null ? null : new ClienteResumo(c.getId(), c.getNome(), c.getCpfCnpj()),
                v.getFormaPagamento(), v.getPrazoDias(), v.getParcelas(), v.getSubtotal(), v.getDesconto(), v.getTotal(),
                valorDevolvido(v), v.getValidoAte(), v.getObservacao(), v.getDocumento(), v.getChaveNota(),
                v.getCriadoPor().getNome(), v.getCriadoEm(), v.getConfirmadoEm(), v.getFaturadoEm(),
                v.getEntregueEm(), v.getCanceladoEm(),
                v.getItens().stream().map(Item::from).toList());
    }

    /** Com o desconto da venda rateado: é o que volta ao cliente. */
    static BigDecimal valorDevolvido(Venda v) {
        return v.getItens().stream()
                .filter(i -> i.getQuantidadeDevolvida().signum() > 0)
                .map(i -> v.valorLiquido(i, i.getQuantidadeDevolvida()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
