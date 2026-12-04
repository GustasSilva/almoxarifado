-- Entrada de mercadorias pelo XML da NF-e do fornecedor.
CREATE TABLE notas_entrada (
    id              BIGSERIAL     PRIMARY KEY,
    chave           VARCHAR(44)   NOT NULL UNIQUE,
    numero          INTEGER       NOT NULL,
    serie           INTEGER       NOT NULL,
    data_emissao    DATE          NOT NULL,
    fornecedor_id   BIGINT        NOT NULL REFERENCES fornecedores(id),
    valor_produtos  NUMERIC(15,2) NOT NULL,
    valor_total     NUMERIC(15,2) NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    -- O arquivo inteiro, como veio do fornecedor: o backup do banco já o leva junto
    xml             TEXT          NOT NULL,
    importada_por   BIGINT        NOT NULL REFERENCES usuarios(id),
    criado_em       TIMESTAMP     NOT NULL DEFAULT NOW(),
    lancada_por     BIGINT        REFERENCES usuarios(id),
    lancada_em      TIMESTAMP
);

CREATE INDEX idx_notas_entrada_emissao ON notas_entrada (data_emissao);

CREATE TABLE notas_entrada_itens (
    id                 BIGSERIAL      PRIMARY KEY,
    nota_entrada_id    BIGINT         NOT NULL REFERENCES notas_entrada(id) ON DELETE CASCADE,
    numero_item        INTEGER        NOT NULL,
    codigo_fornecedor  VARCHAR(60)    NOT NULL,
    descricao          VARCHAR(120)   NOT NULL,
    ncm                VARCHAR(8),
    cest               VARCHAR(7),
    gtin               VARCHAR(14),
    cfop               VARCHAR(4)     NOT NULL,
    origem             INTEGER,
    unidade            VARCHAR(6)     NOT NULL,
    quantidade         NUMERIC(15,4)  NOT NULL,
    valor_unitario     NUMERIC(21,10) NOT NULL,
    valor_produtos     NUMERIC(15,2)  NOT NULL,
    -- Produtos + frete + seguro + outras - desconto + IPI + ST: o MEI não recupera imposto
    custo_total        NUMERIC(15,2)  NOT NULL,
    produto_id         BIGINT         REFERENCES produtos(id),
    fator              NUMERIC(12,4),
    CONSTRAINT uk_notas_entrada_itens UNIQUE (nota_entrada_id, numero_item)
);

-- De-para: o código e a unidade do fornecedor apontam para um produto da loja
CREATE TABLE produtos_fornecedor (
    id                 BIGSERIAL     PRIMARY KEY,
    fornecedor_id      BIGINT        NOT NULL REFERENCES fornecedores(id),
    codigo_fornecedor  VARCHAR(60)   NOT NULL,
    unidade            VARCHAR(6)    NOT NULL,
    produto_id         BIGINT        NOT NULL REFERENCES produtos(id),
    fator              NUMERIC(12,4) NOT NULL,
    atualizado_em      TIMESTAMP     NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_produtos_fornecedor UNIQUE (fornecedor_id, codigo_fornecedor, unidade)
);

ALTER TABLE movimentacoes ADD COLUMN nota_entrada_id BIGINT REFERENCES notas_entrada(id);
CREATE INDEX idx_movimentacoes_nota_entrada ON movimentacoes (nota_entrada_id);
