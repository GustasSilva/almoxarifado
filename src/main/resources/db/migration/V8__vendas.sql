-- Vendas: orçamento -> confirmada (reserva) -> faturada (baixa o estoque) -> entregue, ou cancelada.
CREATE SEQUENCE venda_numero_seq;

CREATE TABLE vendas (
    id               BIGSERIAL     PRIMARY KEY,
    numero           BIGINT        NOT NULL UNIQUE,
    status           VARCHAR(20)   NOT NULL,
    balcao           BOOLEAN       NOT NULL DEFAULT FALSE,
    cliente_id       BIGINT        REFERENCES clientes(id),
    forma_pagamento  VARCHAR(20)   NOT NULL,
    prazo_dias       INTEGER,
    subtotal         NUMERIC(15,2) NOT NULL,
    desconto         NUMERIC(15,2) NOT NULL DEFAULT 0,
    total            NUMERIC(15,2) NOT NULL,
    valido_ate       DATE,
    observacao       VARCHAR(500),
    -- SEM_NOTA ou NOTA_EXTERNA (emitida fora do sistema, informada pela chave)
    documento        VARCHAR(20),
    chave_nota       VARCHAR(44)   UNIQUE,
    criado_por       BIGINT        NOT NULL REFERENCES usuarios(id),
    criado_em        TIMESTAMP     NOT NULL DEFAULT NOW(),
    confirmado_em    TIMESTAMP,
    faturado_em      TIMESTAMP,
    entregue_em      TIMESTAMP,
    cancelado_em     TIMESTAMP
);

CREATE INDEX idx_vendas_status ON vendas (status);
CREATE INDEX idx_vendas_faturado_em ON vendas (faturado_em);

CREATE TABLE vendas_itens (
    id                    BIGSERIAL     PRIMARY KEY,
    venda_id              BIGINT        NOT NULL REFERENCES vendas(id) ON DELETE CASCADE,
    ordem                 INTEGER       NOT NULL,
    produto_id            BIGINT        NOT NULL REFERENCES produtos(id),
    quantidade            NUMERIC(10,3) NOT NULL CHECK (quantidade > 0),
    preco_unitario        NUMERIC(15,4) NOT NULL,
    valor_total           NUMERIC(15,2) NOT NULL,
    -- Custo médio do produto no faturamento: base da margem
    custo_unitario        NUMERIC(15,4),
    quantidade_devolvida  NUMERIC(10,3) NOT NULL DEFAULT 0
);

CREATE INDEX idx_vendas_itens_venda ON vendas_itens (venda_id);

-- Saldo físico continua em estoque_atual; disponível = físico - reservado
ALTER TABLE produtos ADD COLUMN estoque_reservado NUMERIC(10,3) NOT NULL DEFAULT 0;

ALTER TABLE movimentacoes ADD COLUMN venda_id BIGINT REFERENCES vendas(id);
CREATE INDEX idx_movimentacoes_venda ON movimentacoes (venda_id);
