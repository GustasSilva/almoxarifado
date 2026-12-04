package com.almoxarifado.fiscal.nfe.provedor;

/** O que a API diz da nota. Caminhos são para baixar o XML e o DANFE depois. */
public record RetornoNfe(
        Situacao situacao,
        String chave,
        Integer numero,
        Integer serie,
        String mensagem,
        String caminhoXml,
        String caminhoDanfe
) {
    public enum Situacao { PROCESSANDO, AUTORIZADA, REJEITADA, CANCELADA }

    public static RetornoNfe processando() {
        return new RetornoNfe(Situacao.PROCESSANDO, null, null, null, null, null, null);
    }

    public static RetornoNfe rejeitada(String mensagem) {
        return new RetornoNfe(Situacao.REJEITADA, null, null, null, mensagem, null, null);
    }
}
