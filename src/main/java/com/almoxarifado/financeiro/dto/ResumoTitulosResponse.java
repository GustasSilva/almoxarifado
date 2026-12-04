package com.almoxarifado.financeiro.dto;

import java.math.BigDecimal;

public record ResumoTitulosResponse(BigDecimal emAberto, BigDecimal vencido, BigDecimal venceEm7Dias) {}
