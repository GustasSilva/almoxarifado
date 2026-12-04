package com.almoxarifado.financeiro.dto;

import com.almoxarifado.financeiro.entity.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record TituloResponse(
        Long id,
        TipoTitulo tipo,
        StatusTitulo status,
        boolean vencido,
        String descricao,
        Long clienteId,
        String clienteNome,
        Long fornecedorId,
        String fornecedorNome,
        Long vendaId,
        Long notaEntradaId,
        int parcela,
        int totalParcelas,
        String documento,
        LocalDate emissao,
        LocalDate vencimento,
        BigDecimal valor,
        BigDecimal valorBaixado,
        BigDecimal saldo,
        LocalDate quitadoEm,
        String criadoPor,
        LocalDateTime criadoEm,
        List<Baixa> baixas
) {
    public record Baixa(Long id, TipoBaixa tipo, LocalDate data, BigDecimal valor, BigDecimal juros, BigDecimal desconto,
                        MeioPagamento meio, String observacao, String usuario, LocalDateTime criadoEm,
                        LocalDateTime estornadaEm, String estornadaPor) {
        static Baixa from(BaixaTitulo b) {
            return new Baixa(b.getId(), b.getTipo(), b.getData(), b.getValor(), b.getJuros(), b.getDesconto(), b.getMeio(),
                    b.getObservacao(), b.getUsuario().getNome(), b.getCriadoEm(), b.getEstornadaEm(),
                    b.getEstornadaPor() == null ? null : b.getEstornadaPor().getNome());
        }
    }

    public static TituloResponse from(Titulo t) {
        return new TituloResponse(t.getId(), t.getTipo(), t.getStatus(), t.isVencido(), t.getDescricao(),
                t.getCliente() == null ? null : t.getCliente().getId(),
                t.getCliente() == null ? null : t.getCliente().getNome(),
                t.getFornecedor() == null ? null : t.getFornecedor().getId(),
                t.getFornecedor() == null ? null : t.getFornecedor().getRazaoSocial(),
                t.getVendaId(), t.getNotaEntradaId(), t.getParcela(), t.getTotalParcelas(), t.getDocumento(),
                t.getEmissao(), t.getVencimento(), t.getValor(), t.getValorBaixado(), t.getSaldo(), t.getQuitadoEm(),
                t.getCriadoPor().getNome(), t.getCriadoEm(),
                t.getBaixas().stream().map(Baixa::from).toList());
    }
}
