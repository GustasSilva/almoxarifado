package com.almoxarifado.venda.entity;

public enum DocumentoVenda {
    /** Pessoa física sem pedido de nota: o MEI é dispensado de emitir. */
    SEM_NOTA,
    /** Nota emitida fora do sistema (Emissor Sebrae, por exemplo) e informada pela chave. */
    NOTA_EXTERNA,
    /** NF-e emitida pelo sistema: o estoque baixa na autorização. */
    NOTA_SISTEMA
}
