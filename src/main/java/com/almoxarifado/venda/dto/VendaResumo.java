package com.almoxarifado.venda.dto;

import com.almoxarifado.venda.entity.FormaPagamento;
import com.almoxarifado.venda.entity.StatusVenda;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record VendaResumo(
        Long id,
        Long numero,
        StatusVenda status,
        Boolean balcao,
        String clienteNome,
        FormaPagamento formaPagamento,
        BigDecimal total,
        Long quantidadeItens,
        LocalDateTime criadoEm,
        LocalDateTime faturadoEm
) {}
