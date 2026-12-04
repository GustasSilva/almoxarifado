package com.almoxarifado.fiscal.nfe.provedor;

/** Resposta de cancelamento ou carta de correção. Recusado vira exceção de negócio no provedor. */
public record RetornoEvento(String mensagem, Integer sequencia, String caminhoXml, String caminhoPdf) {}
