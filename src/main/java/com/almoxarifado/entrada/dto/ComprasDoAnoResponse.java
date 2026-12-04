package com.almoxarifado.entrada.dto;

import java.math.BigDecimal;

/** Base do limite de 80% de compras do MEI: soma das notas de entrada pela data de emissão. */
public record ComprasDoAnoResponse(int ano, long quantidadeNotas, BigDecimal valorTotal) {}
