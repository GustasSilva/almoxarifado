package com.almoxarifado.fiscal.service;

import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.fiscal.entity.Destino;
import com.almoxarifado.fiscal.entity.ModeloDocumento;
import com.almoxarifado.fiscal.entity.OperacaoFiscal;
import com.almoxarifado.fiscal.entity.RegraFiscal;
import com.almoxarifado.fiscal.repository.RegraFiscalRepository;
import com.almoxarifado.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Escolhe CSOSN e CFOP do item. No MEI não há cálculo de ICMS por item. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegraFiscalService {

    private final RegraFiscalRepository repository;

    public RegraFiscal resolver(RegimeTributario regime, OperacaoFiscal operacao, Destino destino,
                                ModeloDocumento modelo, boolean sujeitoSt) {
        return repository.buscar(regime, operacao, destino, modelo, sujeitoSt).stream()
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        "Sem regra fiscal para %s %s em %s no regime %s.".formatted(
                                operacao, destino, modelo, regime)));
    }
}
