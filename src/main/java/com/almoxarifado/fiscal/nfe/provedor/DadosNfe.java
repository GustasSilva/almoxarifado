package com.almoxarifado.fiscal.nfe.provedor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Tudo o que vai na NF-e, já conferido e calculado pelo sistema. O provedor só traduz para o formato da API.
 * Fica gravado em JSON na nota: é o registro do que foi pedido.
 */
public record DadosNfe(
        String referencia,
        String naturezaOperacao,
        /** 0 entrada, 1 saída. */
        int tipoDocumento,
        /** 1 normal, 4 devolução. */
        int finalidade,
        OffsetDateTime dataEmissao,
        Emitente emitente,
        Destinatario destinatario,
        /** 1 interna, 2 interestadual. */
        int localDestino,
        int consumidorFinal,
        /** 1 presencial. */
        int presencaComprador,
        /** 9 sem frete. */
        int modalidadeFrete,
        List<Item> itens,
        List<Pagamento> pagamentos,
        List<String> chavesReferenciadas,
        BigDecimal valorProdutos,
        BigDecimal valorDesconto,
        BigDecimal valorTotal,
        String informacoesComplementares
) {
    public record Endereco(String logradouro, String numero, String complemento, String bairro, String municipio,
                           String codigoMunicipio, String uf, String cep) {}

    public record Emitente(String cnpj, String razaoSocial, String nomeFantasia, String inscricaoEstadual, int crt,
                           Endereco endereco, String telefone) {}

    /** indicadorIe: 1 contribuinte, 2 isento, 9 não contribuinte. */
    public record Destinatario(String nome, String cpfCnpj, String inscricaoEstadual, int indicadorIe,
                               Endereco endereco, String telefone, String email) {}

    public record Item(int numero, String codigo, String descricao, String ncm, String cest, String gtin, String cfop,
                       String unidade, BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal valorBruto,
                       BigDecimal valorDesconto, int origem, String csosn, String cstPisCofins) {}

    /**
     * indicador: 0 à vista, 1 a prazo. forma: código tPag (01 dinheiro, 03 crédito, 04 débito, 20 PIX estático,
     * 90 sem pagamento, 99 outros). tipoIntegracao: 2 não integrado, nos cartões.
     */
    public record Pagamento(int indicador, String forma, String descricao, BigDecimal valor, Integer tipoIntegracao) {}
}
