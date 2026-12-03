package com.almoxarifado.fiscal.entity;

public enum OperacaoFiscal {
    VENDA,
    /** Entrada: o cliente devolve o que comprou. */
    DEVOLUCAO_VENDA,
    /** Saída: a loja devolve ao fornecedor. */
    DEVOLUCAO_COMPRA,
    /** Saída para venda fora do estabelecimento. */
    REMESSA,
    RETORNO_REMESSA
}
