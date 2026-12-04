package com.almoxarifado.fiscal.nfe;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.fiscal.nfe.provedor.DadosNfe;
import com.almoxarifado.fiscal.nfe.provedor.FocusNfeProvedor;
import com.almoxarifado.fiscal.nfe.provedor.ProvedorFiscal;
import com.almoxarifado.fiscal.nfe.provedor.RetornoNfe;
import com.almoxarifado.shared.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** O cliente da Focus NFe contra respostas gravadas da documentação, sem rede. */
class FocusNfeProvedorTest {

    static final String HOMOLOGACAO = "https://homologacao.focusnfe.com.br";
    static final String BASIC = "Basic " + Base64.getEncoder().encodeToString("token-teste:".getBytes(StandardCharsets.UTF_8));
    static final String CHAVE = "52270211222333000181550010000000121000000123";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer api = MockRestServiceServer.bindTo(builder).build();

    private FocusNfeProvedor focus(AmbienteFiscal ambiente) {
        return new FocusNfeProvedor(builder, ambiente, "token-teste", new ObjectMapper());
    }

    @Test
    void emissaoMandaOsCamposDaFocusEMarcaAHomologacao() {
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe?ref=venda-1-abc"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", BASIC))
                .andExpect(jsonPath("$.natureza_operacao").value("Venda de mercadoria"))
                .andExpect(jsonPath("$.data_emissao").value("2027-02-10T09:30:00-03:00"))
                .andExpect(jsonPath("$.regime_tributario_emitente").value(4))
                .andExpect(jsonPath("$.cnpj_emitente").value("11222333000181"))
                .andExpect(jsonPath("$.nome_destinatario").value("NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL"))
                .andExpect(jsonPath("$.cnpj_destinatario").value("11444777000161"))
                .andExpect(jsonPath("$.indicador_inscricao_estadual_destinatario").value(9))
                .andExpect(jsonPath("$.inscricao_estadual_destinatario").doesNotExist())
                .andExpect(jsonPath("$.items[0].cfop").value("5102"))
                .andExpect(jsonPath("$.items[0].icms_situacao_tributaria").value("102"))
                .andExpect(jsonPath("$.items[0].pis_situacao_tributaria").value("99"))
                .andExpect(jsonPath("$.items[0].valor_desconto").value(5.0))
                .andExpect(jsonPath("$.formas_pagamento[0].forma_pagamento").value("20"))
                .andExpect(jsonPath("$.notas_referenciadas").doesNotExist())
                .andRespond(withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"cnpj_emitente\":\"11222333000181\",\"ref\":\"venda-1-abc\",\"status\":\"processando_autorizacao\"}"));

        RetornoNfe retorno = focus(AmbienteFiscal.HOMOLOGACAO).emitir(dados());

        assertThat(retorno.situacao()).isEqualTo(RetornoNfe.Situacao.PROCESSANDO);
        api.verify();
    }

    @Test
    void producaoVaiParaOEnderecoDeProducaoComONomeReal() {
        api.expect(requestTo("https://api.focusnfe.com.br/v2/nfe?ref=venda-1-abc"))
                .andExpect(jsonPath("$.nome_destinatario").value("Construtora Exemplo"))
                .andRespond(withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"status\":\"processando_autorizacao\"}"));

        focus(AmbienteFiscal.PRODUCAO).emitir(dados());
        api.verify();
    }

    @Test
    void erroDeValidacaoViraRejeicaoComOsCampos() {
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe?ref=venda-1-abc"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY).contentType(MediaType.APPLICATION_JSON).body("""
                        {"codigo":"erro_validacao_schema","mensagem":"Erro na validação do Schema XML",
                         "erros":[{"codigo":"erro_validacao_schema","mensagem":"Element 'cMun': '' is not a valid value","campo":"cMun"}]}
                        """));

        RetornoNfe retorno = focus(AmbienteFiscal.HOMOLOGACAO).emitir(dados());

        assertThat(retorno.situacao()).isEqualTo(RetornoNfe.Situacao.REJEITADA);
        assertThat(retorno.mensagem()).contains("cMun: Element 'cMun'");
    }

    @Test
    void referenciaJaRecebidaSegueOQueAConsultaDisser() {
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe?ref=venda-1-abc"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"codigo\":\"already_processed\",\"mensagem\":\"Nota fiscal já autorizada\"}"));
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe/venda-1-abc"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"status":"autorizado","status_sefaz":"100","mensagem_sefaz":"Autorizado o uso da NF-e",
                         "chave_nfe":"NFe%s","numero":"12","serie":"1",
                         "caminho_xml_nota_fiscal":"/arquivos_development/12/%s-nfe.xml","caminho_danfe":"/arquivos_development/12/%s.pdf"}
                        """.formatted(CHAVE, CHAVE, CHAVE), MediaType.APPLICATION_JSON));

        RetornoNfe retorno = focus(AmbienteFiscal.HOMOLOGACAO).emitir(dados());

        assertThat(retorno.situacao()).isEqualTo(RetornoNfe.Situacao.AUTORIZADA);
        assertThat(retorno.chave()).isEqualTo(CHAVE);
        assertThat(retorno.numero()).isEqualTo(12);
        assertThat(retorno.mensagem()).isEqualTo("100 - Autorizado o uso da NF-e");
        assertThat(retorno.caminhoDanfe()).endsWith(CHAVE + ".pdf");
    }

    @Test
    void rejeicaoDaSefazTrazOCodigo() {
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe/venda-1-abc"))
                .andRespond(withSuccess("""
                        {"status":"erro_autorizacao","status_sefaz":"778","mensagem_sefaz":"Rejeição: Informado NCM inexistente"}
                        """, MediaType.APPLICATION_JSON));

        RetornoNfe retorno = focus(AmbienteFiscal.HOMOLOGACAO).consultar("venda-1-abc");

        assertThat(retorno.situacao()).isEqualTo(RetornoNfe.Situacao.REJEITADA);
        assertThat(retorno.mensagem()).isEqualTo("778 - Rejeição: Informado NCM inexistente");
    }

    @Test
    void apiForaDoArOuTokenErradoNaoDecidemNada() {
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe/venda-1-abc")).andRespond(withServerError());
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe/venda-1-abc")).andRespond(withUnauthorizedRequest());
        var focus = focus(AmbienteFiscal.HOMOLOGACAO);

        assertThatThrownBy(() -> focus.consultar("venda-1-abc")).isInstanceOf(ProvedorFiscal.FalhaComunicacao.class);
        assertThatThrownBy(() -> focus.consultar("venda-1-abc"))
                .isInstanceOf(ProvedorFiscal.FalhaComunicacao.class)
                .hasMessageContaining("token");
    }

    @Test
    void cancelamentoECartaDeCorrecao() {
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe/venda-1-abc"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(jsonPath("$.justificativa").value("Cliente desistiu da compra"))
                .andRespond(withSuccess("""
                        {"status_sefaz":"135","mensagem_sefaz":"Evento registrado e vinculado a NF-e","status":"cancelado",
                         "caminho_xml_cancelamento":"/arquivos_development/12/%s-can.xml"}
                        """.formatted(CHAVE), MediaType.APPLICATION_JSON));
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe/venda-1-abc/carta_correcao"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.correcao").value("Endereço de entrega: Rua 3"))
                .andRespond(withSuccess("""
                        {"status_sefaz":"135","mensagem_sefaz":"Evento registrado","status":"autorizado",
                         "caminho_xml_carta_correcao":"/cce.xml","caminho_pdf_carta_correcao":"/cce.pdf","numero_carta_correcao":2}
                        """, MediaType.APPLICATION_JSON));
        var focus = focus(AmbienteFiscal.HOMOLOGACAO);

        var cancelamento = focus.cancelar("venda-1-abc", "Cliente desistiu da compra");
        assertThat(cancelamento.caminhoXml()).endsWith("-can.xml");
        var carta = focus.cartaCorrecao("venda-1-abc", "Endereço de entrega: Rua 3");
        assertThat(carta.sequencia()).isEqualTo(2);
        assertThat(carta.caminhoPdf()).isEqualTo("/cce.pdf");
    }

    @Test
    void cancelamentoRecusadoPelaSefazViraMensagem() {
        api.expect(requestTo(HOMOLOGACAO + "/v2/nfe/venda-1-abc"))
                .andRespond(withSuccess("""
                        {"status_sefaz":"501","mensagem_sefaz":"Rejeição: Prazo de cancelamento superior ao previsto na Legislação","status":"erro_cancelamento"}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> focus(AmbienteFiscal.HOMOLOGACAO).cancelar("venda-1-abc", "Cliente desistiu da compra"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("501 - Rejeição: Prazo de cancelamento");
    }

    static DadosNfe dados() {
        var endereco = new DadosNfe.Endereco("Rua 1", "100", null, "Centro", "Goiânia", "5208707", "GO", "74000000");
        return new DadosNfe("venda-1-abc", "Venda de mercadoria", 1, 1,
                OffsetDateTime.of(2027, 2, 10, 12, 30, 0, 0, ZoneOffset.UTC),
                new DadosNfe.Emitente("11222333000181", "Loja Teste", null, "101234567", 4, endereco, null),
                new DadosNfe.Destinatario("Construtora Exemplo", "11444777000161", null, 9, endereco, null, null),
                1, 1, 1, 9,
                List.of(new DadosNfe.Item(1, "NF-CIM", "Cimento", "25232910", null, null, "5102", "UN",
                        new BigDecimal("2"), new BigDecimal("40.00"), new BigDecimal("80.00"), new BigDecimal("5.00"),
                        0, "102", "99")),
                List.of(new DadosNfe.Pagamento(0, "20", null, new BigDecimal("75.00"), null)),
                List.of(), new BigDecimal("80.00"), new BigDecimal("5.00"), new BigDecimal("75.00"), null);
    }
}
