package com.almoxarifado.venda.dto;

/** Sem chave: venda sem nota. Com chave: nota emitida fora do sistema. */
public record FaturamentoRequest(String chaveNota) {}
