package com.almoxarifado.romaneio;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.movimentacao.repository.MovimentacaoRepository;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
@WithMockUser(roles = "OPERADOR")
class RomaneioTest {

    @Autowired MockMvc mvc;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired MovimentacaoRepository movimentacaoRepository;

    private Produto produto;

    @BeforeEach
    void preparar() {
        produto = produtoRepository.saveAndFlush(Produto.builder()
                .codigo("ROM-1").nome("Parafuso").unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal("5")).build());
    }

    @Test
    void naoMovimentaEstoqueNemExigeSaldo() throws Exception {
        cadastrarEmpresa();
        long antes = movimentacaoRepository.count();

        emitir("10", "0.15").andExpect(status().isCreated())
                .andExpect(jsonPath("$.itens[0].produtoId").value(produto.getId()));

        assertThat(movimentacaoRepository.count()).isEqualTo(antes);
        assertThat(produtoRepository.findById(produto.getId()).orElseThrow().getEstoqueAtual()).isEqualByComparingTo("5");
    }

    @Test
    void totalSomaOsItensJaArredondados() throws Exception {
        cadastrarEmpresa();

        emitir("33", "0.0371").andExpect(jsonPath("$.itens[0].valorTotal").value(1.22))
                .andExpect(jsonPath("$.valorTotal").value(1.22));
    }

    @Test
    void pdfMostraEmpresaPrecoComQuatroCasasEAvisoDeSemValorFiscal() throws Exception {
        cadastrarEmpresa();
        String json = emitir("33", "0.0371").andReturn().getResponse().getContentAsString();
        String id = json.replaceFirst("\\{\"id\":(\\d+).*", "$1");

        byte[] pdf = mvc.perform(get("/api/romaneios/" + id + "/pdf"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        String texto = new PdfTextExtractor(new PdfReader(pdf)).getTextFromPage(1);
        assertThat(texto).contains("ROMANEIO", "Loja Teste", "0,0371", "1,22", "sem valor fiscal")
                .doesNotContainIgnoringCase("nota fiscal")
                .doesNotContain("NF-e", "CNPJ/CPF");
    }

    @Test
    void semEmpresaCadastradaNaoEmite() throws Exception {
        emitir("1", "1").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Cadastre os dados da empresa antes de emitir documentos."));
    }

    private ResultActions emitir(String quantidade, String preco) throws Exception {
        return mvc.perform(post("/api/romaneios").contentType(MediaType.APPLICATION_JSON).content("""
                {"tipo":"SAIDA","destinatarioNome":"Maria","destinatarioCnpjCpf":"",
                 "itens":[{"produtoId":%d,"descricao":"Parafuso","quantidade":%s,"unidadeMedida":"UN","precoUnitario":%s}]}
                """.formatted(produto.getId(), quantidade, preco)));
    }

    private void cadastrarEmpresa() {
        var empresa = new Empresa();
        empresa.setRazaoSocial("Loja Teste");
        empresa.setCnpj("11222333000181");
        empresa.setRegime(RegimeTributario.MEI);
        empresa.setDataInicioAtividade(LocalDate.of(2027, 2, 1));
        empresaRepository.saveAndFlush(empresa);
    }
}
