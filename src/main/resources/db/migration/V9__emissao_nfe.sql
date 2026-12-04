-- Emissão de NF-e pelo sistema, por uma API fiscal (Focus NFe).

-- PIS/COFINS no Simples: CST 99 (outras operações), sem valor. Conferir com o contador.
ALTER TABLE regras_fiscais ADD COLUMN cst_pis_cofins VARCHAR(2);
UPDATE regras_fiscais SET cst_pis_cofins = '99';
ALTER TABLE regras_fiscais ALTER COLUMN cst_pis_cofins SET NOT NULL;

CREATE TABLE notas_fiscais (
    id              BIGSERIAL     PRIMARY KEY,
    -- Referência enviada à API: identifica a nota lá, e reenviar com ela não duplica
    referencia      VARCHAR(50)   NOT NULL UNIQUE,
    venda_id        BIGINT        NOT NULL REFERENCES vendas(id),
    -- VENDA ou DEVOLUCAO
    finalidade      VARCHAR(20)   NOT NULL,
    -- PROCESSANDO, AUTORIZADA, REJEITADA ou CANCELADA
    status          VARCHAR(20)   NOT NULL,
    -- PRODUCAO, HOMOLOGACAO ou SIMULACAO: só PRODUCAO tem valor fiscal
    ambiente        VARCHAR(20)   NOT NULL,
    provedor        VARCHAR(20)   NOT NULL,
    destinatario    VARCHAR(150)  NOT NULL,
    -- Para onde vão o DANFE e o XML depois da autorização
    email_destino   VARCHAR(150),
    -- Motivo da devolução
    observacao      VARCHAR(300),
    valor_total     NUMERIC(15,2) NOT NULL,
    numero          INTEGER,
    serie           INTEGER,
    chave           VARCHAR(44)   UNIQUE,
    protocolo       VARCHAR(20),
    mensagem        VARCHAR(2000),
    -- Os dados da nota como foram montados na emissão (JSON): o que se pediu fica registrado
    requisicao      TEXT          NOT NULL,
    caminho_xml     VARCHAR(300),
    caminho_danfe   VARCHAR(300),
    xml             TEXT,
    danfe           BYTEA,
    enviada_em      TIMESTAMP,
    proxima_consulta TIMESTAMP,
    consultas       INTEGER       NOT NULL DEFAULT 0,
    email_enviado_em TIMESTAMP,
    criado_por      BIGINT        NOT NULL REFERENCES usuarios(id),
    criado_em       TIMESTAMP     NOT NULL DEFAULT NOW(),
    autorizada_em   TIMESTAMP,
    cancelada_em    TIMESTAMP
);

CREATE INDEX idx_notas_fiscais_venda ON notas_fiscais (venda_id);
CREATE INDEX idx_notas_fiscais_status ON notas_fiscais (status);

-- NF-e de devolução: o que volta de cada item da venda, lançado no estoque na autorização
CREATE TABLE notas_fiscais_itens_devolucao (
    nota_fiscal_id  BIGINT        NOT NULL REFERENCES notas_fiscais(id),
    venda_item_id   BIGINT        NOT NULL REFERENCES vendas_itens(id),
    quantidade      NUMERIC(10,3) NOT NULL CHECK (quantidade > 0),
    PRIMARY KEY (nota_fiscal_id, venda_item_id)
);

-- Outbox: o pedido de envio nasce na mesma transação da nota; um worker envia depois
CREATE TABLE fiscal_outbox (
    id                 BIGSERIAL     PRIMARY KEY,
    nota_fiscal_id     BIGINT        NOT NULL REFERENCES notas_fiscais(id),
    criado_em          TIMESTAMP     NOT NULL DEFAULT NOW(),
    tentativas         INTEGER       NOT NULL DEFAULT 0,
    proxima_tentativa  TIMESTAMP     NOT NULL DEFAULT NOW(),
    ultimo_erro        VARCHAR(1000),
    processado_em      TIMESTAMP
);

CREATE INDEX idx_fiscal_outbox_pendente ON fiscal_outbox (proxima_tentativa) WHERE processado_em IS NULL;

-- Cancelamento e carta de correção
CREATE TABLE notas_fiscais_eventos (
    id              BIGSERIAL     PRIMARY KEY,
    nota_fiscal_id  BIGINT        NOT NULL REFERENCES notas_fiscais(id),
    tipo            VARCHAR(20)   NOT NULL,
    sequencia       INTEGER,
    texto           VARCHAR(1000) NOT NULL,
    mensagem        VARCHAR(500),
    caminho_xml     VARCHAR(300),
    caminho_pdf     VARCHAR(300),
    xml             TEXT,
    pdf             BYTEA,
    criado_por      BIGINT        NOT NULL REFERENCES usuarios(id),
    criado_em       TIMESTAMP     NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notas_fiscais_eventos_nota ON notas_fiscais_eventos (nota_fiscal_id);
