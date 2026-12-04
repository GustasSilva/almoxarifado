package com.almoxarifado.mei;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.financeiro.service.CaixaService;
import com.almoxarifado.mei.dto.PainelMeiResponse.Faixa;
import com.almoxarifado.mei.dto.PainelMeiResponse.FaixaCompras;
import com.almoxarifado.mei.service.MeiService;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.service.MovimentacaoService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.documento.ChaveAcesso;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.venda.dto.BalcaoRequest;
import com.almoxarifado.venda.dto.DevolucaoRequest;
import com.almoxarifado.venda.dto.VendaRequest;
import com.almoxarifado.venda.dto.VendaResponse;
import com.almoxarifado.venda.entity.FormaPagamento;
import com.almoxarifado.venda.service.VendaService;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class MeiTest {

    static final String CNPJ_LOJA = "11222333000181";

    @Autowired MockMvc mvc;
    @Autowired MeiService mei;
    @Autowired VendaService vendas;
    @Autowired CaixaService caixa;
    @Autowired MovimentacaoService movimentacoes;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired EntityManager em;

    private Produto tinta;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        caixa.abrir(BigDecimal.ZERO);
        var empresa = new Empresa();
        empresa.setRazaoSocial("Loja Teste");
        empresa.setCnpj(CNPJ_LOJA);
        empresa.setRegime(RegimeTributario.MEI);
        empresa.setDataInicioAtividade(LocalDate.of(2027, 3, 15));
        empresaRepository.saveAndFlush(empresa);
        tinta = produtoRepository.saveAndFlush(Produto.builder()
                .codigo("MEI-TIN").nome("Tinta").unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal("5000")).precoCusto(new BigDecimal("10.00"))
                .build());
    }

    @Test
    void tetoProporcionalNoAnoDeAberturaEReceitaSemAsDevolucoes() {
        faturadaEm(balcao("10", "100.00", null, null), "2027-04-10");
        faturadaEm(balcao("5", "100.00", null, chave(1)), "2027-05-02");
        var comDesconto = balcao("2", "100.00", "20.00", null);
        faturadaEm(comDesconto, "2027-05-20");
        vendas.devolver(comDesconto.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(comDesconto.itens().getFirst().id(), BigDecimal.ONE)), null));
        em.createNativeQuery("UPDATE movimentacoes SET criado_em = '2027-06-03 10:00' WHERE motivo = 'DEVOLUCAO_CLIENTE'")
                .executeUpdate();
        compraManual("10", "30.00", "2027-05-21");

        var painel = mei.painel(2027);

        assertThat(painel.anoDeInicio()).isTrue();
        assertThat(painel.mesInicial()).isEqualTo(3);
        assertThat(painel.meses()).isEqualTo(10);
        assertThat(painel.limiteAnual()).isEqualByComparingTo("110000.00");
        assertThat(painel.limite()).isEqualByComparingTo("91666.67");
        assertThat(painel.limiteDeOutroAno()).isFalse();
        assertThat(painel.mensal().get(3).semDocumento()).isEqualByComparingTo("1000.00");
        assertThat(painel.mensal().get(4).semDocumento()).isEqualByComparingTo("180.00");
        assertThat(painel.mensal().get(4).comDocumento()).isEqualByComparingTo("500.00");
        assertThat(painel.mensal().get(4).compras()).isEqualByComparingTo("300.00");
        assertThat(painel.mensal().get(5).devolucoes()).isEqualByComparingTo("90.00");
        assertThat(painel.mensal().get(5).receita()).isEqualByComparingTo("-90.00");
        assertThat(painel.receita()).isEqualByComparingTo("1590.00");
        assertThat(painel.percentual()).isEqualByComparingTo("1.7");
        assertThat(painel.faixa()).isEqualTo(Faixa.NORMAL);
        assertThat(painel.compras()).isEqualByComparingTo("300.00");
        assertThat(painel.percentualCompras()).isEqualByComparingTo("18.9");
        assertThat(painel.regraComprasVale()).isFalse();

        var segundoAno = mei.painel(2028);
        assertThat(segundoAno.meses()).isEqualTo(12);
        assertThat(segundoAno.limite()).isEqualByComparingTo("140000.00");
        assertThat(segundoAno.regraComprasVale()).isTrue();
        assertThat(segundoAno.receita()).isEqualByComparingTo("0");
        assertThat(segundoAno.percentualCompras()).isNull();

        var foraDaTabela = mei.painel(2031);
        assertThat(foraDaTabela.limiteAnual()).isEqualByComparingTo("140000.00");
        assertThat(foraDaTabela.limiteDeOutroAno()).isTrue();

        assertThatThrownBy(() -> mei.painel(2026))
                .isInstanceOf(BusinessException.class).hasMessageContaining("começou em 15/03/2027");
    }

    @Test
    void alertasDoTetoEDasCompras() {
        assertThat(MeiService.faixa(new BigDecimal("69.9"))).isEqualTo(Faixa.NORMAL);
        assertThat(MeiService.faixa(new BigDecimal("70.0"))).isEqualTo(Faixa.ATENCAO);
        assertThat(MeiService.faixa(new BigDecimal("90.0"))).isEqualTo(Faixa.PERTO);
        assertThat(MeiService.faixa(new BigDecimal("100.0"))).isEqualTo(Faixa.PERTO);
        assertThat(MeiService.faixa(new BigDecimal("100.1"))).isEqualTo(Faixa.PASSOU);
        assertThat(MeiService.faixa(new BigDecimal("120.0"))).isEqualTo(Faixa.PASSOU);
        assertThat(MeiService.faixa(new BigDecimal("120.1"))).isEqualTo(Faixa.PASSOU_MUITO);

        faturadaEm(balcao("1000", "100.00", null, null), "2028-02-01");
        compraManual("850", "100.00", "2028-02-05");

        var painel = mei.painel(2028);
        assertThat(painel.percentual()).isEqualByComparingTo("71.4");
        assertThat(painel.faixa()).isEqualTo(Faixa.ATENCAO);
        assertThat(painel.percentualCompras()).isEqualByComparingTo("85.0");
        assertThat(painel.faixaCompras()).isEqualTo(FaixaCompras.PASSOU);
    }

    @Test
    void painelERelatoriosPelaApi() throws Exception {
        faturadaEm(balcao("10", "100.00", null, null), "2027-04-10");

        mvc.perform(get("/api/mei/painel").param("ano", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receita").value(1000.0))
                .andExpect(jsonPath("$.faixa").value("NORMAL"))
                .andExpect(jsonPath("$.fonteLimite").value("LC 238/2026"))
                .andExpect(jsonPath("$.mensal.length()").value(12));
        mvc.perform(get("/api/mei/painel"))
                .andExpect(jsonPath("$.ano").value(Math.max(LocalDate.now().getYear(), 2027)));

        byte[] mensal = mvc.perform(get("/api/mei/relatorio-mensal").param("ano", "2027").param("mes", "4"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();
        String texto = new PdfTextExtractor(new PdfReader(mensal)).getTextFromPage(1);
        assertThat(texto).contains("RELATÓRIO MENSAL DAS RECEITAS BRUTAS", "Abril de 2027", "R$ 1.000,00", "11.222.333/0001-81");

        byte[] anual = mvc.perform(get("/api/mei/relatorio-anual").param("ano", "2027"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new PdfTextExtractor(new PdfReader(anual)).getTextFromPage(1))
                .contains("RESUMO ANUAL DAS RECEITAS BRUTAS", "DASN-Simei", "R$ 1.000,00", "R$ 91.666,67");

        mvc.perform(get("/api/mei/relatorio-mensal").param("ano", "2027").param("mes", "13"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/mei/painel").param("ano", "2020"))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---------- apoio ----------

    private VendaResponse balcao(String quantidade, String preco, String desconto, String chave) {
        var request = new VendaRequest(null, FormaPagamento.DINHEIRO, null, desconto == null ? null : new BigDecimal(desconto),
                null, null, List.of(new VendaRequest.Item(tinta.getId(), new BigDecimal(quantidade), new BigDecimal(preco))));
        return vendas.venderNoBalcao(new BalcaoRequest(request, chave));
    }

    private void faturadaEm(VendaResponse venda, String data) {
        em.createNativeQuery("UPDATE vendas SET faturado_em = :quando, entregue_em = :quando WHERE id = :id")
                .setParameter("quando", LocalDate.parse(data).atTime(10, 0))
                .setParameter("id", venda.id())
                .executeUpdate();
    }

    private void compraManual(String quantidade, String preco, String data) {
        var mov = movimentacoes.registrar(new MovimentacaoRequest(TipoMovimentacao.ENTRADA, MotivoMovimentacao.COMPRA,
                tinta.getId(), new BigDecimal(quantidade), new BigDecimal(preco), null, null, null));
        em.createNativeQuery("UPDATE movimentacoes SET criado_em = :quando WHERE id = :id")
                .setParameter("quando", LocalDateTime.parse(data + "T11:00"))
                .setParameter("id", mov.id())
                .executeUpdate();
    }

    private static String chave(int numero) {
        String base = "52" + "2705" + CNPJ_LOJA + "55" + "001" + "%09d".formatted(numero) + "1" + "12345678";
        return base + ChaveAcesso.digito(base);
    }
}
