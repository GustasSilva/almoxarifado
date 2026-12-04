-- Financeiro e painel do MEI: caixa do balcão, contas a receber e a pagar, teto do MEI.

-- Teto anual do MEI. Muda por lei: atualizar por migração, como a tabela fiscal.
CREATE TABLE limites_mei (
    ano          INTEGER       PRIMARY KEY,
    valor_anual  NUMERIC(15,2) NOT NULL,
    fonte        VARCHAR(200)  NOT NULL
);

INSERT INTO limites_mei (ano, valor_anual, fonte) VALUES
    (2026,  81000.00, 'LC 123/2006, art. 18-A, § 1º'),
    (2027, 110000.00, 'LC 238/2026'),
    (2028, 140000.00, 'LC 238/2026 (condicionado às leis orçamentárias de 2027 a 2029)');

-- Venda a prazo em parcelas: uma a cada prazo_dias
ALTER TABLE vendas ADD COLUMN parcelas INTEGER CHECK (parcelas BETWEEN 1 AND 12);
UPDATE vendas SET parcelas = 1 WHERE forma_pagamento = 'PRAZO';

-- Contas a receber (vendas a prazo) e a pagar (compras e despesas)
CREATE TABLE titulos (
    id               BIGSERIAL     PRIMARY KEY,
    -- RECEBER ou PAGAR
    tipo             VARCHAR(10)   NOT NULL,
    -- ABERTO, PAGO ou CANCELADO; vencido é ABERTO com vencimento passado
    status           VARCHAR(10)   NOT NULL,
    descricao        VARCHAR(200)  NOT NULL,
    cliente_id       BIGINT        REFERENCES clientes(id),
    fornecedor_id    BIGINT        REFERENCES fornecedores(id),
    venda_id         BIGINT        REFERENCES vendas(id),
    nota_entrada_id  BIGINT        REFERENCES notas_entrada(id),
    parcela          INTEGER       NOT NULL DEFAULT 1,
    total_parcelas   INTEGER       NOT NULL DEFAULT 1,
    -- Número da duplicata, do boleto...
    documento        VARCHAR(60),
    emissao          DATE          NOT NULL,
    vencimento       DATE          NOT NULL,
    valor            NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    -- Pago mais desconto concedido: o que já saiu do valor
    valor_baixado    NUMERIC(15,2) NOT NULL DEFAULT 0,
    criado_por       BIGINT        NOT NULL REFERENCES usuarios(id),
    criado_em        TIMESTAMP     NOT NULL DEFAULT NOW(),
    quitado_em       DATE,
    cancelado_em     TIMESTAMP,
    CHECK (valor_baixado >= 0 AND valor_baixado <= valor)
);

CREATE INDEX idx_titulos_aberto ON titulos (tipo, vencimento) WHERE status = 'ABERTO';
CREATE INDEX idx_titulos_venda ON titulos (venda_id);
CREATE INDEX idx_titulos_cliente ON titulos (cliente_id);

-- Caixa do balcão: um aberto por vez
CREATE TABLE caixas (
    id               BIGSERIAL     PRIMARY KEY,
    -- ABERTO ou FECHADO
    status           VARCHAR(10)   NOT NULL,
    -- Troco com que o caixa abre
    valor_inicial    NUMERIC(15,2) NOT NULL CHECK (valor_inicial >= 0),
    aberto_por       BIGINT        NOT NULL REFERENCES usuarios(id),
    aberto_em        TIMESTAMP     NOT NULL DEFAULT NOW(),
    -- Dinheiro que devia ter na gaveta e o que foi contado no fechamento
    valor_esperado   NUMERIC(15,2),
    valor_contado    NUMERIC(15,2),
    observacao       VARCHAR(300),
    fechado_por      BIGINT        REFERENCES usuarios(id),
    fechado_em       TIMESTAMP
);

CREATE UNIQUE INDEX uq_caixa_aberto ON caixas (status) WHERE status = 'ABERTO';

CREATE TABLE caixa_movimentos (
    id               BIGSERIAL     PRIMARY KEY,
    -- Nulo: o processo de fundo da NF-e registrou com o caixa já fechado
    caixa_id         BIGINT        REFERENCES caixas(id),
    -- VENDA, RECEBIMENTO, DEVOLUCAO, ESTORNO, SUPRIMENTO, SANGRIA ou PAGAMENTO
    tipo             VARCHAR(20)   NOT NULL,
    -- DINHEIRO, PIX, DEBITO, CREDITO, BOLETO ou TRANSFERENCIA
    meio             VARCHAR(20)   NOT NULL,
    -- Positivo entra, negativo sai
    valor            NUMERIC(15,2) NOT NULL CHECK (valor <> 0),
    descricao        VARCHAR(200)  NOT NULL,
    venda_id         BIGINT        REFERENCES vendas(id),
    titulo_id        BIGINT        REFERENCES titulos(id),
    usuario_id       BIGINT        NOT NULL REFERENCES usuarios(id),
    criado_em        TIMESTAMP     NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_caixa_movimentos_caixa ON caixa_movimentos (caixa_id);
CREATE INDEX idx_caixa_movimentos_venda ON caixa_movimentos (venda_id);

-- Baixas dos títulos: pagamento (parcial ou total) ou abatimento de devolução
CREATE TABLE titulos_baixas (
    id                 BIGSERIAL     PRIMARY KEY,
    titulo_id          BIGINT        NOT NULL REFERENCES titulos(id),
    -- PAGAMENTO ou DEVOLUCAO
    tipo               VARCHAR(20)   NOT NULL,
    data               DATE          NOT NULL,
    -- Abate do valor do título
    valor              NUMERIC(15,2) NOT NULL CHECK (valor >= 0),
    -- Juros e multa de atraso: entram no dinheiro, não no título nem na receita bruta
    juros              NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (juros >= 0),
    -- Desconto concedido na quitação: abate do título sem entrar dinheiro
    desconto           NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (desconto >= 0),
    meio               VARCHAR(20),
    observacao         VARCHAR(200),
    caixa_movimento_id BIGINT        REFERENCES caixa_movimentos(id),
    usuario_id         BIGINT        NOT NULL REFERENCES usuarios(id),
    criado_em          TIMESTAMP     NOT NULL DEFAULT NOW(),
    estornada_em       TIMESTAMP,
    estornada_por      BIGINT        REFERENCES usuarios(id),
    CHECK (valor + desconto > 0)
);

CREATE INDEX idx_titulos_baixas_titulo ON titulos_baixas (titulo_id);
