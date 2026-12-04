package com.almoxarifado.movimentacao.dto;

import java.util.List;

public record InventarioResponse(int ajustados, int semDiferenca, List<MovimentacaoResponse> movimentacoes) {}
