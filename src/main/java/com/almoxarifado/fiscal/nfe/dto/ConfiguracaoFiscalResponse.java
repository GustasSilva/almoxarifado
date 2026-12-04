package com.almoxarifado.fiscal.nfe.dto;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;

/** Para a tela saber se oferece a emissão e avisar quando a nota não tem valor fiscal. */
public record ConfiguracaoFiscalResponse(boolean ativo, String provedor, AmbienteFiscal ambiente) {}
