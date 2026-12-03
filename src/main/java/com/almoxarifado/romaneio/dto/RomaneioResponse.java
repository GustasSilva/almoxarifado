package com.almoxarifado.romaneio.dto;

import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.romaneio.entity.Romaneio;
import com.almoxarifado.romaneio.entity.RomaneioItem;
import com.almoxarifado.romaneio.entity.StatusRomaneio;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record RomaneioResponse(
        Long id,
        String numero,
        TipoMovimentacao tipo,
        StatusRomaneio status,
        String emitenteRazaoSocial,
        String emitenteCnpj,
        String destinatarioNome,
        String destinatarioCnpjCpf,
        LocalDateTime dataEmissao,
        BigDecimal valorTotal,
        String observacao,
        List<ItemResponse> itens,
        LocalDateTime criadoEm
) {
    public record ItemResponse(
            Long id,
            Long produtoId,
            String descricao,
            BigDecimal quantidade,
            String unidadeMedida,
            BigDecimal precoUnitario,
            BigDecimal valorTotal
    ) {
        public static ItemResponse from(RomaneioItem item) {
            return new ItemResponse(
                    item.getId(),
                    item.getProduto() != null ? item.getProduto().getId() : null,
                    item.getDescricao(),
                    item.getQuantidade(),
                    item.getUnidadeMedida(),
                    item.getPrecoUnitario(),
                    item.getValorTotal()
            );
        }
    }

    public static RomaneioResponse from(Romaneio romaneio) {
        return new RomaneioResponse(
                romaneio.getId(),
                romaneio.getNumero(),
                romaneio.getTipo(),
                romaneio.getStatus(),
                romaneio.getEmitenteRazaoSocial(),
                romaneio.getEmitenteCnpj(),
                romaneio.getDestinatarioNome(),
                romaneio.getDestinatarioCnpjCpf(),
                romaneio.getDataEmissao(),
                romaneio.getValorTotal(),
                romaneio.getObservacao(),
                romaneio.getItens().stream().map(ItemResponse::from).toList(),
                romaneio.getCriadoEm()
        );
    }
}
