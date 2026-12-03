-- O documento interno não tem valor fiscal e não movimenta estoque.
-- O nome "nota fiscal" fica livre para a NF-e de verdade.
ALTER TABLE notas_fiscais RENAME TO romaneios;
ALTER TABLE notas_fiscais_itens RENAME TO romaneios_itens;
ALTER TABLE romaneios_itens RENAME COLUMN nota_fiscal_id TO romaneio_id;

ALTER SEQUENCE nota_fiscal_numero_seq RENAME TO romaneio_numero_seq;
ALTER SEQUENCE notas_fiscais_id_seq RENAME TO romaneios_id_seq;
ALTER SEQUENCE notas_fiscais_itens_id_seq RENAME TO romaneios_itens_id_seq;

ALTER INDEX idx_notas_fiscais_numero RENAME TO idx_romaneios_numero;
ALTER INDEX idx_notas_fiscais_data_emissao RENAME TO idx_romaneios_data_emissao;
ALTER INDEX idx_notas_fiscais_itens_nf RENAME TO idx_romaneios_itens_romaneio;

-- A série era sempre 001, e o PDF passa a ser gerado na hora do download
ALTER TABLE romaneios
    DROP COLUMN serie,
    DROP COLUMN pdf_path;
