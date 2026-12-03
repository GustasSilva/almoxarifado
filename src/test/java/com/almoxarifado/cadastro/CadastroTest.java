package com.almoxarifado.cadastro;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.produto.repository.ProdutoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
@WithMockUser(roles = "ADMIN")
class CadastroTest {

    private static final String EMPRESA = """
            {"razaoSocial":"Loja Teste","cnpj":"11.222.333/0001-81","regime":"MEI",
             "dataInicioAtividade":"2027-02-01",
             "endereco":{"cep":"74000-000","logradouro":"Rua 1","numero":"10","municipio":"Goiânia",
                         "codigoMunicipio":"5208707","uf":"go"}}
            """;

    @Autowired MockMvc mvc;
    @Autowired ProdutoRepository produtoRepository;

    // --- empresa

    @Test
    void empresaESalvaUmaUnicaVez() throws Exception {
        mvc.perform(get("/api/empresa")).andExpect(status().isNotFound());

        enviar("PUT", "/api/empresa", EMPRESA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cnpj").value("11222333000181"))
                .andExpect(jsonPath("$.crt").value(4))
                .andExpect(jsonPath("$.endereco.uf").value("GO"));
        enviar("PUT", "/api/empresa", EMPRESA.replace("Loja Teste", "Loja Nova")).andExpect(status().isOk());

        mvc.perform(get("/api/empresa")).andExpect(jsonPath("$.razaoSocial").value("Loja Nova"));
    }

    @Test
    @WithMockUser(roles = "OPERADOR")
    void operadorNaoAlteraEmpresa() throws Exception {
        enviar("PUT", "/api/empresa", EMPRESA).andExpect(status().isForbidden());
    }

    @Test
    void semEmpresaCadastradaNaoEmiteNota() throws Exception {
        enviar("POST", "/api/notas-fiscais", """
                {"tipo":"SAIDA","destinatarioNome":"Maria",
                 "itens":[{"descricao":"Item","quantidade":1,"unidadeMedida":"UN","precoUnitario":1}]}""")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Cadastre os dados da empresa antes de emitir documentos."));
    }

    // --- cliente

    @Test
    void clienteEEncontradoPorNomeOuDocumento() throws Exception {
        enviar("POST", "/api/clientes", """
                {"nome":"Serralheria Silva","cpfCnpj":"11.222.333/0001-81"}""").andExpect(status().isCreated());
        enviar("POST", "/api/clientes", """
                {"nome":"Maria","cpfCnpj":"529.982.247-25"}""").andExpect(status().isCreated());

        mvc.perform(get("/api/clientes")).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/clientes").param("busca", "silva")).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/clientes").param("busca", "529.982")).andExpect(jsonPath("$.content[0].nome").value("Maria"));
    }

    @Test
    void clienteRecusaDocumentoErradoOuRepetido() throws Exception {
        enviar("POST", "/api/clientes", """
                {"nome":"A","cpfCnpj":"529.982.247-24"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.cpfCnpj").value("CPF ou CNPJ inválido"));

        enviar("POST", "/api/clientes", """
                {"nome":"A","cpfCnpj":"52998224725"}""").andExpect(status().isCreated());
        enviar("POST", "/api/clientes", """
                {"nome":"B","cpfCnpj":"529.982.247-25"}""").andExpect(status().isUnprocessableEntity());
    }

    @Test
    void contribuinteExigeInscricaoEstadual() throws Exception {
        enviar("POST", "/api/clientes", """
                {"nome":"A","indicadorIe":"CONTRIBUINTE"}""").andExpect(status().isUnprocessableEntity());
        enviar("POST", "/api/clientes", """
                {"nome":"A","indicadorIe":"CONTRIBUINTE","inscricaoEstadual":"10.103.119-1"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inscricaoEstadual").value("101031191"));
    }

    // --- fornecedor

    @Test
    void variosFornecedoresSemCnpj() throws Exception {
        enviar("POST", "/api/fornecedores", """
                {"razaoSocial":"A","cnpj":""}""").andExpect(status().isCreated());
        enviar("POST", "/api/fornecedores", """
                {"razaoSocial":"B","cnpj":""}""").andExpect(status().isCreated());
    }

    @Test
    void fornecedorAceitaCnpjComLetrasEDetectaRepetido() throws Exception {
        enviar("POST", "/api/fornecedores", """
                {"razaoSocial":"A","cnpj":"12.ABC.345/01DE-35"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cnpj").value("12ABC34501DE35"));
        enviar("POST", "/api/fornecedores", """
                {"razaoSocial":"B","cnpj":"12abc34501de35"}""").andExpect(status().isUnprocessableEntity());
    }

    // --- produto

    @Test
    void produtoGuardaDadosFiscaisEFracaoDeCentavo() throws Exception {
        enviar("POST", "/api/produtos", """
                {"codigo":"PAR-1","nome":"Parafuso","unidadeMedida":"UN","estoqueMinimo":0,
                 "precoCusto":0.0371,"precoVenda":0.15,"unidadeCompra":"CX","fatorConversao":100,
                 "ncm":"7318.15.00","cest":"","gtin":"7891000315507","sujeitoSt":true}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ncm").value("73181500"))
                .andExpect(jsonPath("$.cest").doesNotExist())
                .andExpect(jsonPath("$.origem").value(0));

        produtoRepository.flush();
        var produto = produtoRepository.findByCodigo("PAR-1").orElseThrow();
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo(new BigDecimal("0.0371"));
        assertThat(produto.getFatorConversao()).isEqualByComparingTo("100");
        assertThat(produto.getSujeitoSt()).isTrue();
    }

    @Test
    void produtoSimplesUsaAMesmaUnidadeNaCompra() throws Exception {
        enviar("POST", "/api/produtos", produto("P-1", ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unidadeCompra").value("UN"))
                .andExpect(jsonPath("$.fatorConversao").value(1));
    }

    @Test
    void produtoRecusaDadosInconsistentes() throws Exception {
        enviar("POST", "/api/produtos", produto("P-1", ",\"fatorConversao\":100")).andExpect(status().isUnprocessableEntity());
        enviar("POST", "/api/produtos", produto("P-1", ",\"ncm\":\"123\"")).andExpect(status().isBadRequest());
        enviar("POST", "/api/produtos", produto("P-1", ",\"gtin\":\"7891000315508\"")).andExpect(status().isBadRequest());
        enviar("POST", "/api/produtos", produto("P-1", ",\"precoCusto\":0.00001")).andExpect(status().isBadRequest());

        enviar("POST", "/api/produtos", produto("P-1", ",\"gtin\":\"7891000315507\"")).andExpect(status().isCreated());
        enviar("POST", "/api/produtos", produto("P-2", ",\"gtin\":\"7891000315507\"")).andExpect(status().isUnprocessableEntity());
    }

    private static String produto(String codigo, String extra) {
        return "{\"codigo\":\"%s\",\"nome\":\"Teste\",\"unidadeMedida\":\"UN\",\"estoqueMinimo\":0%s}".formatted(codigo, extra);
    }

    private ResultActions enviar(String metodo, String url, String json) throws Exception {
        var requisicao = metodo.equals("PUT") ? put(url) : post(url);
        return mvc.perform(requisicao.contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
