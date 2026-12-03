-- Empresa (emitente): sempre uma única linha
CREATE TABLE empresa (
    id                    INTEGER PRIMARY KEY CHECK (id = 1),
    razao_social          VARCHAR(150) NOT NULL,
    nome_fantasia         VARCHAR(150),
    cnpj                  VARCHAR(14)  NOT NULL,
    inscricao_estadual    VARCHAR(14),
    regime                VARCHAR(20)  NOT NULL,
    data_inicio_atividade DATE         NOT NULL,
    telefone              VARCHAR(20),
    email                 VARCHAR(150),
    cep                   VARCHAR(8),
    logradouro            VARCHAR(60),
    numero                VARCHAR(10),
    complemento           VARCHAR(60),
    bairro                VARCHAR(60),
    municipio             VARCHAR(60),
    codigo_municipio      VARCHAR(7),
    uf                    VARCHAR(2),
    atualizado_em         TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- Clientes
CREATE TABLE clientes (
    id                 BIGSERIAL PRIMARY KEY,
    nome               VARCHAR(150)   NOT NULL,
    cpf_cnpj           VARCHAR(14) UNIQUE,
    inscricao_estadual VARCHAR(14),
    indicador_ie       VARCHAR(20)    NOT NULL DEFAULT 'NAO_CONTRIBUINTE',
    contato            VARCHAR(100),
    telefone           VARCHAR(20),
    email              VARCHAR(150),
    prazo_dias         INTEGER        NOT NULL DEFAULT 0 CHECK (prazo_dias >= 0),
    limite_credito     NUMERIC(15, 2) NOT NULL DEFAULT 0 CHECK (limite_credito >= 0),
    cep                VARCHAR(8),
    logradouro         VARCHAR(60),
    numero             VARCHAR(10),
    complemento        VARCHAR(60),
    bairro             VARCHAR(60),
    municipio          VARCHAR(60),
    codigo_municipio   VARCHAR(7),
    uf                 VARCHAR(2),
    ativo              BOOLEAN        NOT NULL DEFAULT TRUE,
    criado_em          TIMESTAMP      NOT NULL DEFAULT NOW(),
    atualizado_em      TIMESTAMP      NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_clientes_nome ON clientes (LOWER(nome));

-- Fornecedores: IE, endereço e CNPJ guardado sem pontuação, como vem no XML
ALTER TABLE fornecedores
    ADD COLUMN inscricao_estadual VARCHAR(14),
    ADD COLUMN cep                VARCHAR(8),
    ADD COLUMN logradouro         VARCHAR(60),
    ADD COLUMN numero             VARCHAR(10),
    ADD COLUMN complemento        VARCHAR(60),
    ADD COLUMN bairro             VARCHAR(60),
    ADD COLUMN municipio          VARCHAR(60),
    ADD COLUMN codigo_municipio   VARCHAR(7),
    ADD COLUMN uf                 VARCHAR(2);
UPDATE fornecedores SET cnpj = NULLIF(UPPER(REGEXP_REPLACE(cnpj, '[^0-9A-Za-z]', '', 'g')), '');
ALTER TABLE fornecedores ALTER COLUMN cnpj TYPE VARCHAR(14);

-- Produtos: dados fiscais, preço de venda e conversão compra -> venda.
-- unidade_medida continua sendo a unidade de estoque e de venda.
ALTER TABLE produtos
    ADD COLUMN ncm             VARCHAR(8),
    ADD COLUMN cest            VARCHAR(7),
    ADD COLUMN origem          INTEGER        NOT NULL DEFAULT 0 CHECK (origem BETWEEN 0 AND 8),
    ADD COLUMN gtin            VARCHAR(14) UNIQUE,
    ADD COLUMN sujeito_st      BOOLEAN        NOT NULL DEFAULT FALSE,
    ADD COLUMN preco_venda     NUMERIC(15, 4),
    ADD COLUMN peso_kg         NUMERIC(10, 4),
    ADD COLUMN unidade_compra  VARCHAR(10),
    ADD COLUMN fator_conversao NUMERIC(12, 4) NOT NULL DEFAULT 1 CHECK (fator_conversao > 0);
UPDATE produtos SET unidade_compra = unidade_medida;
ALTER TABLE produtos ALTER COLUMN unidade_compra SET NOT NULL;

-- Custo unitário de parafuso é fração de centavo
ALTER TABLE produtos ALTER COLUMN preco_custo TYPE NUMERIC(15, 4);
ALTER TABLE movimentacoes ALTER COLUMN preco_unitario TYPE NUMERIC(15, 4);

-- O endereço do emitente agora é montado a partir dos campos da empresa
ALTER TABLE notas_fiscais ALTER COLUMN emitente_endereco TYPE VARCHAR(400);
