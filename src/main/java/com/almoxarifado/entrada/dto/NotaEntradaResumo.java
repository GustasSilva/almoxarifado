package com.almoxarifado.entrada.dto;

import com.almoxarifado.entrada.entity.StatusNotaEntrada;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Linha da lista de notas de entrada. */
public record NotaEntradaResumo(
        Long id,
        String chave,
        Integer numero,
        Integer serie,
        LocalDate dataEmissao,
        Long fornecedorId,
        String fornecedorNome,
        String fornecedorCnpj,
        BigDecimal valorTotal,
        StatusNotaEntrada status,
        Long quantidadeItens,
        LocalDateTime criadoEm
) {}
