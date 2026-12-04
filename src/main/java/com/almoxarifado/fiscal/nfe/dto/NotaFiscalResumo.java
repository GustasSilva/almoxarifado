package com.almoxarifado.fiscal.nfe.dto;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.fiscal.nfe.entity.FinalidadeNota;
import com.almoxarifado.fiscal.nfe.entity.StatusNotaFiscal;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record NotaFiscalResumo(
        Long id,
        Long vendaId,
        Long vendaNumero,
        FinalidadeNota finalidade,
        StatusNotaFiscal status,
        AmbienteFiscal ambiente,
        Integer numero,
        Integer serie,
        String chave,
        String destinatario,
        BigDecimal valorTotal,
        String mensagem,
        LocalDateTime criadoEm,
        LocalDateTime autorizadaEm
) {}
