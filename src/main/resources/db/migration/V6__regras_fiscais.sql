-- Regime + operação + destino + modelo (+ ST) -> CSOSN e CFOP.
-- sujeito_st nulo vale para itens com e sem ST.
CREATE TABLE regras_fiscais (
    id          BIGSERIAL    PRIMARY KEY,
    regime      VARCHAR(20)  NOT NULL,
    operacao    VARCHAR(20)  NOT NULL,
    destino     VARCHAR(15)  NOT NULL,
    modelo      VARCHAR(4)   NOT NULL,
    sujeito_st  BOOLEAN,
    csosn       VARCHAR(3)   NOT NULL,
    cfop        VARCHAR(4)   NOT NULL,
    fonte       VARCHAR(200) NOT NULL,
    CONSTRAINT uk_regras_fiscais UNIQUE NULLS NOT DISTINCT (regime, operacao, destino, modelo, sujeito_st)
);

-- MEI (CRT 4), conferido na NT 2024.001 v1.20 do Portal da NF-e, em vigor em produção desde 01/04/2025.
-- O MEI não usa CSOSN 500 nem CFOP 5.405: item com ST sai igual ao sem ST.
INSERT INTO regras_fiscais (regime, operacao, destino, modelo, csosn, cfop, fonte) VALUES
    ('MEI', 'VENDA',            'INTERNA',       'NFE',  '102', '5102', 'NT 2024.001 v1.20, regras N12a-80 e N12a-90'),
    ('MEI', 'VENDA',            'INTERESTADUAL', 'NFE',  '102', '6102', 'NT 2024.001 v1.20, regras N12a-80 e N12a-90'),
    ('MEI', 'VENDA',            'INTERNA',       'NFCE', '102', '5102', 'NT 2024.001 v1.20, regras N12a-81 e N12a-91'),
    ('MEI', 'DEVOLUCAO_VENDA',  'INTERNA',       'NFE',  '900', '1202', 'NT 2024.001 v1.20, regras N12a-90 e I08-140'),
    ('MEI', 'DEVOLUCAO_VENDA',  'INTERESTADUAL', 'NFE',  '900', '2202', 'NT 2024.001 v1.20, regras N12a-90 e I08-140'),
    ('MEI', 'DEVOLUCAO_COMPRA', 'INTERNA',       'NFE',  '900', '5202', 'NT 2024.001 v1.20, regras N12a-90 e I08-140'),
    ('MEI', 'DEVOLUCAO_COMPRA', 'INTERESTADUAL', 'NFE',  '900', '6202', 'NT 2024.001 v1.20, regras N12a-90 e I08-140'),
    ('MEI', 'REMESSA',          'INTERNA',       'NFE',  '900', '5904', 'NT 2024.001 v1.20, regra N12a-90'),
    ('MEI', 'REMESSA',          'INTERESTADUAL', 'NFE',  '900', '6904', 'NT 2024.001 v1.20, regra N12a-90'),
    ('MEI', 'RETORNO_REMESSA',  'INTERNA',       'NFE',  '900', '1904', 'NT 2024.001 v1.20, regra N12a-90'),
    ('MEI', 'RETORNO_REMESSA',  'INTERESTADUAL', 'NFE',  '900', '2904', 'NT 2024.001 v1.20, regra N12a-90');
