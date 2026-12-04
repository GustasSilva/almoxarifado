package com.almoxarifado.fiscal.nfe.provedor;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.shared.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Focus NFe (doc.focusnfe.com.br). Token na autenticação básica, como usuário e sem senha.
 * A emissão é assíncrona: POST /v2/nfe?ref= e o resultado sai em GET /v2/nfe/{ref} ou pelo webhook.
 * A numeração fica com a Focus.
 */
public class FocusNfeProvedor implements ProvedorFiscal {

    /** A SEFAZ recusa nota de homologação com outro nome de destinatário. */
    static final String NOME_HOMOLOGACAO = "NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL";

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final RestClient http;
    private final AmbienteFiscal ambiente;
    private final ObjectMapper json;

    public FocusNfeProvedor(RestClient.Builder builder, AmbienteFiscal ambiente, String token, ObjectMapper json) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("FOCUS_TOKEN não informado.");
        }
        if (ambiente == AmbienteFiscal.SIMULACAO) {
            throw new IllegalStateException("A Focus NFe só tem produção e homologação.");
        }
        this.ambiente = ambiente;
        this.json = json;
        this.http = builder
                .baseUrl(ambiente == AmbienteFiscal.PRODUCAO
                        ? "https://api.focusnfe.com.br" : "https://homologacao.focusnfe.com.br")
                .defaultHeaders(h -> h.setBasicAuth(token, ""))
                .build();
    }

    public String nome() {
        return "focus";
    }

    public AmbienteFiscal ambiente() {
        return ambiente;
    }

    public RetornoNfe emitir(DadosNfe dados) {
        try {
            String resposta = http.post().uri("/v2/nfe?ref={ref}", dados.referencia())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(corpo(dados))
                    .retrieve().body(String.class);
            return ler(arvore(resposta));
        } catch (RestClientResponseException e) {
            JsonNode erro = arvoreOuVazia(e.getResponseBodyAsString());
            String codigo = erro.path("codigo").asText("");
            if (e.getStatusCode().value() == 422 && ("already_processed".equals(codigo) || "pending_operation".equals(codigo))) {
                // A Focus já recebeu esta referência (reenvio depois de uma queda): vale o que a consulta disser
                return consultar(dados.referencia());
            }
            if (e.getStatusCode().value() == 422 || e.getStatusCode().value() == 400) {
                return RetornoNfe.rejeitada(mensagemDeErro(erro, e.getStatusText()));
            }
            throw falha(e);
        } catch (RestClientException e) {
            throw falha(e);
        }
    }

    public RetornoNfe consultar(String referencia) {
        try {
            return ler(arvore(http.get().uri("/v2/nfe/{ref}", referencia).retrieve().body(String.class)));
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return RetornoNfe.rejeitada("A Focus NFe não encontrou a nota. Emita de novo.");
            }
            throw falha(e);
        } catch (RestClientException e) {
            throw falha(e);
        }
    }

    public RetornoEvento cancelar(String referencia, String justificativa) {
        JsonNode r = evento(() -> http.method(HttpMethod.DELETE).uri("/v2/nfe/{ref}", referencia)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("justificativa", justificativa))
                .retrieve().body(String.class));
        if (!"cancelado".equals(r.path("status").asText())) {
            throw new BusinessException("A SEFAZ recusou o cancelamento: " + mensagemSefaz(r));
        }
        return new RetornoEvento(mensagemSefaz(r), null, texto(r, "caminho_xml_cancelamento"), null);
    }

    public RetornoEvento cartaCorrecao(String referencia, String correcao) {
        JsonNode r = evento(() -> http.post().uri("/v2/nfe/{ref}/carta_correcao", referencia)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("correcao", correcao))
                .retrieve().body(String.class));
        if (!"autorizado".equals(r.path("status").asText())) {
            throw new BusinessException("A SEFAZ recusou a carta de correção: " + mensagemSefaz(r));
        }
        return new RetornoEvento(mensagemSefaz(r), inteiro(r, "numero_carta_correcao"),
                texto(r, "caminho_xml_carta_correcao"), texto(r, "caminho_pdf_carta_correcao"));
    }

    public void enviarEmail(String referencia, List<String> emails) {
        evento(() -> http.post().uri("/v2/nfe/{ref}/email", referencia)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("emails", emails))
                .retrieve().body(String.class));
    }

    public byte[] baixar(String caminho) {
        try {
            var pedido = caminho.startsWith("http") ? http.get().uri(java.net.URI.create(caminho)) : http.get().uri(caminho);
            byte[] conteudo = pedido.retrieve().body(byte[].class);
            if (conteudo == null || conteudo.length == 0) {
                throw new FalhaComunicacao("Arquivo vazio em " + caminho, null);
            }
            return conteudo;
        } catch (RestClientException e) {
            throw falha(e);
        }
    }

    // ---- montagem do JSON da Focus ----

    Map<String, Object> corpo(DadosNfe d) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("natureza_operacao", d.naturezaOperacao());
        c.put("data_emissao", d.dataEmissao().atZoneSameInstant(FUSO).format(DATA_HORA));
        c.put("tipo_documento", d.tipoDocumento());
        c.put("finalidade_emissao", d.finalidade());
        c.put("local_destino", d.localDestino());
        c.put("consumidor_final", d.consumidorFinal());
        c.put("presenca_comprador", d.presencaComprador());
        c.put("modalidade_frete", d.modalidadeFrete());

        var e = d.emitente();
        c.put("cnpj_emitente", e.cnpj());
        c.put("nome_emitente", e.razaoSocial());
        colocar(c, "nome_fantasia_emitente", e.nomeFantasia());
        c.put("inscricao_estadual_emitente", e.inscricaoEstadual());
        c.put("regime_tributario_emitente", e.crt());
        c.put("logradouro_emitente", e.endereco().logradouro());
        c.put("numero_emitente", e.endereco().numero());
        c.put("bairro_emitente", e.endereco().bairro());
        c.put("municipio_emitente", e.endereco().municipio());
        c.put("uf_emitente", e.endereco().uf());
        c.put("cep_emitente", e.endereco().cep());
        colocar(c, "telefone_emitente", e.telefone());

        var dest = d.destinatario();
        c.put("nome_destinatario", ambiente == AmbienteFiscal.HOMOLOGACAO ? NOME_HOMOLOGACAO : dest.nome());
        c.put(dest.cpfCnpj().length() == 14 ? "cnpj_destinatario" : "cpf_destinatario", dest.cpfCnpj());
        c.put("indicador_inscricao_estadual_destinatario", dest.indicadorIe());
        colocar(c, "inscricao_estadual_destinatario", dest.indicadorIe() == 1 ? dest.inscricaoEstadual() : null);
        c.put("logradouro_destinatario", dest.endereco().logradouro());
        c.put("numero_destinatario", dest.endereco().numero());
        c.put("bairro_destinatario", dest.endereco().bairro());
        c.put("municipio_destinatario", dest.endereco().municipio());
        c.put("uf_destinatario", dest.endereco().uf());
        c.put("cep_destinatario", dest.endereco().cep());
        c.put("pais_destinatario", "Brasil");
        colocar(c, "telefone_destinatario", dest.telefone());
        colocar(c, "email_destinatario", dest.email());

        c.put("valor_produtos", d.valorProdutos());
        c.put("valor_desconto", d.valorDesconto());
        c.put("valor_total", d.valorTotal());

        List<Map<String, Object>> itens = new ArrayList<>();
        for (var i : d.itens()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("numero_item", i.numero());
            item.put("codigo_produto", i.codigo());
            item.put("descricao", i.descricao());
            item.put("cfop", i.cfop());
            item.put("codigo_ncm", i.ncm());
            colocar(item, "cest", i.cest());
            colocar(item, "codigo_barras_comercial", i.gtin());
            colocar(item, "codigo_barras_tributavel", i.gtin());
            item.put("unidade_comercial", i.unidade());
            item.put("quantidade_comercial", i.quantidade());
            item.put("valor_unitario_comercial", i.valorUnitario());
            item.put("unidade_tributavel", i.unidade());
            item.put("quantidade_tributavel", i.quantidade());
            item.put("valor_unitario_tributavel", i.valorUnitario());
            item.put("valor_bruto", i.valorBruto());
            if (i.valorDesconto().signum() > 0) item.put("valor_desconto", i.valorDesconto());
            item.put("inclui_no_total", 1);
            item.put("icms_origem", i.origem());
            item.put("icms_situacao_tributaria", i.csosn());
            item.put("pis_situacao_tributaria", i.cstPisCofins());
            item.put("cofins_situacao_tributaria", i.cstPisCofins());
            itens.add(item);
        }
        c.put("items", itens);

        List<Map<String, Object>> pagamentos = new ArrayList<>();
        for (var p : d.pagamentos()) {
            Map<String, Object> pag = new LinkedHashMap<>();
            pag.put("indicador_pagamento", p.indicador());
            pag.put("forma_pagamento", p.forma());
            colocar(pag, "descricao_pagamento", p.descricao());
            pag.put("valor_pagamento", p.valor());
            if (p.tipoIntegracao() != null) pag.put("tipo_integracao", p.tipoIntegracao());
            pagamentos.add(pag);
        }
        c.put("formas_pagamento", pagamentos);

        if (!d.chavesReferenciadas().isEmpty()) {
            c.put("notas_referenciadas", d.chavesReferenciadas().stream().map(k -> Map.of("chave_nfe", k)).toList());
        }
        colocar(c, "informacoes_adicionais_contribuinte", d.informacoesComplementares());
        return c;
    }

    // ---- leitura da resposta ----

    private RetornoNfe ler(JsonNode r) {
        String status = r.path("status").asText("");
        return switch (status) {
            case "processando_autorizacao" -> RetornoNfe.processando();
            case "autorizado" -> new RetornoNfe(RetornoNfe.Situacao.AUTORIZADA, chave(r),
                    inteiro(r, "numero"), inteiro(r, "serie"), mensagemSefaz(r),
                    texto(r, "caminho_xml_nota_fiscal"), texto(r, "caminho_danfe"));
            case "cancelado" -> new RetornoNfe(RetornoNfe.Situacao.CANCELADA, chave(r),
                    inteiro(r, "numero"), inteiro(r, "serie"), mensagemSefaz(r), null, null);
            case "erro_autorizacao", "denegado" -> RetornoNfe.rejeitada(mensagemDeErro(r, status));
            default -> throw new FalhaComunicacao("Situação desconhecida da Focus NFe: " + status, null);
        };
    }

    /** A Focus devolve a chave com o prefixo "NFe" do Id do XML. */
    private static String chave(JsonNode r) {
        String chave = texto(r, "chave_nfe");
        return chave != null && chave.startsWith("NFe") ? chave.substring(3) : chave;
    }

    private static String mensagemDeErro(JsonNode r, String padrao) {
        List<String> partes = new ArrayList<>();
        String sefaz = mensagemSefaz(r);
        if (sefaz != null) partes.add(sefaz);
        for (JsonNode e : r.path("erros")) {
            String campo = e.path("campo").asText("");
            String msg = e.path("mensagem").asText("");
            partes.add(campo.isEmpty() ? msg : campo + ": " + msg);
        }
        if (partes.isEmpty() && r.hasNonNull("mensagem")) partes.add(r.get("mensagem").asText());
        String texto = partes.isEmpty() ? padrao : String.join("; ", partes);
        return texto.length() > 2000 ? texto.substring(0, 2000) : texto;
    }

    private static String mensagemSefaz(JsonNode r) {
        String status = texto(r, "status_sefaz");
        String mensagem = texto(r, "mensagem_sefaz");
        if (mensagem == null) return null;
        return status == null ? mensagem : status + " - " + mensagem;
    }

    private JsonNode evento(java.util.function.Supplier<String> chamada) {
        try {
            return arvore(chamada.get());
        } catch (RestClientResponseException e) {
            JsonNode erro = arvoreOuVazia(e.getResponseBodyAsString());
            if (e.getStatusCode().is4xxClientError()) {
                throw new BusinessException("A Focus NFe recusou o pedido: " + mensagemDeErro(erro, e.getStatusText()));
            }
            throw falha(e);
        } catch (RestClientException e) {
            throw falha(e);
        }
    }

    private JsonNode arvore(String corpo) {
        try {
            return json.readTree(corpo == null ? "{}" : corpo);
        } catch (Exception e) {
            throw new FalhaComunicacao("Resposta da Focus NFe ilegível.", e);
        }
    }

    private JsonNode arvoreOuVazia(String corpo) {
        try {
            return json.readTree(corpo == null || corpo.isBlank() ? "{}" : corpo);
        } catch (Exception e) {
            return json.createObjectNode();
        }
    }

    private static FalhaComunicacao falha(RestClientException e) {
        if (e instanceof RestClientResponseException r && (r.getStatusCode().value() == 401 || r.getStatusCode().value() == 403)) {
            return new FalhaComunicacao("A Focus NFe recusou o token (HTTP " + r.getStatusCode().value() + ").", e);
        }
        return new FalhaComunicacao("Sem resposta da Focus NFe: " + e.getMessage(), e);
    }

    private static String texto(JsonNode r, String campo) {
        JsonNode v = r.get(campo);
        return v == null || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }

    private static Integer inteiro(JsonNode r, String campo) {
        String v = texto(r, campo);
        try {
            return v == null ? null : Integer.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void colocar(Map<String, Object> mapa, String campo, Object valor) {
        if (valor instanceof String s ? !s.isBlank() : valor != null) mapa.put(campo, valor);
    }
}
