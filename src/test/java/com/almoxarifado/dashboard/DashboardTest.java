package com.almoxarifado.dashboard;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.dashboard.dto.VendasPeriodoResponse;
import com.almoxarifado.dashboard.dto.VendasPeriodoResponse.Periodo;
import com.almoxarifado.dashboard.service.VendasPeriodoService;
import com.almoxarifado.financeiro.service.CaixaService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.venda.dto.BalcaoRequest;
import com.almoxarifado.venda.dto.DevolucaoRequest;
import com.almoxarifado.venda.dto.VendaRequest;
import com.almoxarifado.venda.dto.VendaResponse;
import com.almoxarifado.venda.entity.FormaPagamento;
import com.almoxarifado.venda.service.VendaService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class DashboardTest {

    @Autowired MockMvc mvc;
    @Autowired VendasPeriodoService service;
    @Autowired VendaService vendas;
    @Autowired CaixaService caixa;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired EntityManager em;

    private final LocalDate hoje = LocalDate.now();
    private Produto tinta;
    private Produto prego;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        caixa.abrir(BigDecimal.ZERO);
        tinta = produto("TIN");
        prego = produto("PRE");
    }

    @Test
    void vendasPorDiaComDevolucaoEFormaDePagamento() {
        vender(0, FormaPagamento.PIX, null, item(tinta, "1", "30.00"));
        var comDesconto = vender(5, FormaPagamento.DINHEIRO, "20.00", item(tinta, "2", "100.00"));
        vender(5, FormaPagamento.PIX, null, item(prego, "10", "2.00"));
        devolver(comDesconto, 2);
        // Os 7 dias anteriores vão do 13º ao 7º dia atrás
        vender(7, FormaPagamento.DINHEIRO, null, item(prego, "10", "5.00"));
        vender(13, FormaPagamento.DINHEIRO, null, item(prego, "10", "4.00"));
        vender(14, FormaPagamento.DINHEIRO, null, item(prego, "10", "90.00"));

        var r = service.vendas(Periodo.DIAS_7);

        assertThat(r.inicio()).isEqualTo(hoje.minusDays(6));
        assertThat(r.serie()).extracting(VendasPeriodoResponse.Ponto::inicio)
                .containsExactly(hoje.minusDays(6), hoje.minusDays(5), hoje.minusDays(4), hoje.minusDays(3),
                        hoje.minusDays(2), hoje.minusDays(1), hoje);
        assertThat(r.serie()).extracting(p -> p.receita().toPlainString())
                .containsExactly("0.00", "200.00", "0.00", "0.00", "-90.00", "0.00", "30.00");
        assertThat(r.serie()).extracting(VendasPeriodoResponse.Ponto::vendas)
                .containsExactly(0L, 2L, 0L, 0L, 0L, 0L, 1L);
        assertThat(r.receita()).isEqualByComparingTo("140.00");
        assertThat(r.vendas()).isEqualTo(3);
        assertThat(r.valorMedio()).isEqualByComparingTo("46.67");
        assertThat(r.receitaHoje()).isEqualByComparingTo("30.00");
        assertThat(r.vendasHoje()).isEqualTo(1);
        assertThat(r.receitaAnterior()).isEqualByComparingTo("90.00");
        assertThat(r.formas()).extracting(VendasPeriodoResponse.Forma::forma).containsExactly(FormaPagamento.values());
        assertThat(r.formas()).extracting(f -> f.receita().toPlainString())
                .containsExactly("90.00", "50.00", "0.00", "0.00", "0.00");
        // Tinta: 30 + 180 - 90; prego: 20
        assertThat(r.maisVendidos()).extracting(VendasPeriodoResponse.MaisVendido::nome).containsExactly("TIN", "PRE");
        assertThat(r.maisVendidos().getFirst().receita()).isEqualByComparingTo("120.00");
        assertThat(r.maisVendidos().getFirst().quantidade()).isEqualByComparingTo("2");
    }

    @Test
    void dozeMesesSomaPorMesENaoComparaComTempoSemLoja() {
        vender(0, FormaPagamento.DINHEIRO, null, item(tinta, "1", "10.00"));
        LocalDate haDoisMeses = hoje.withDayOfMonth(1).minusMonths(2);
        venderEm(haDoisMeses.atTime(9, 0), FormaPagamento.DEBITO, null, item(tinta, "1", "40.00"));
        venderEm(haDoisMeses.plusDays(20).atTime(18, 0), FormaPagamento.CREDITO, null, item(tinta, "1", "60.00"));

        var r = service.vendas(Periodo.MESES_12);

        assertThat(r.serie()).hasSize(12);
        assertThat(r.serie().getFirst().inicio()).isEqualTo(hoje.withDayOfMonth(1).minusMonths(11));
        assertThat(r.serie().get(9).receita()).isEqualByComparingTo("100.00");
        assertThat(r.serie().get(9).vendas()).isEqualTo(2);
        assertThat(r.serie().get(11).receita()).isEqualByComparingTo("10.00");
        assertThat(r.receita()).isEqualByComparingTo("110.00");
        assertThat(r.receitaAnterior()).isNull();
    }

    @Test
    void pelaApi() throws Exception {
        mvc.perform(get("/api/dashboard/vendas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo").value("DIAS_30"))
                .andExpect(jsonPath("$.serie.length()").value(30))
                .andExpect(jsonPath("$.receita").value(0.0))
                .andExpect(jsonPath("$.valorMedio").isEmpty())
                .andExpect(jsonPath("$.receitaAnterior").isEmpty())
                .andExpect(jsonPath("$.maisVendidos").isEmpty());
        mvc.perform(get("/api/dashboard/vendas").param("periodo", "SEMANA")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estoque.produtosAtivos").value(2));
    }

    // ---------- apoio ----------

    private Produto produto(String codigo) {
        return produtoRepository.saveAndFlush(Produto.builder()
                .codigo(codigo).nome(codigo).unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal("1000")).precoCusto(BigDecimal.ONE)
                .build());
    }

    private static VendaRequest.Item item(Produto produto, String quantidade, String preco) {
        return new VendaRequest.Item(produto.getId(), new BigDecimal(quantidade), new BigDecimal(preco));
    }

    private VendaResponse vender(int diasAtras, FormaPagamento forma, String desconto, VendaRequest.Item item) {
        return venderEm(hoje.minusDays(diasAtras).atStartOfDay(), forma, desconto, item);
    }

    private VendaResponse venderEm(LocalDateTime quando, FormaPagamento forma, String desconto, VendaRequest.Item item) {
        var venda = vendas.venderNoBalcao(new BalcaoRequest(new VendaRequest(null, forma, null,
                desconto == null ? null : new BigDecimal(desconto), null, null, List.of(item)), null));
        em.flush();
        em.createNativeQuery("UPDATE vendas SET faturado_em = :quando, entregue_em = :quando WHERE id = :id")
                .setParameter("quando", quando).setParameter("id", venda.id()).executeUpdate();
        return venda;
    }

    /** Volta uma unidade do primeiro item. */
    private void devolver(VendaResponse venda, int diasAtras) {
        vendas.devolver(venda.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(venda.itens().getFirst().id(), BigDecimal.ONE)), null));
        em.flush();
        em.createNativeQuery("UPDATE movimentacoes SET criado_em = :quando WHERE motivo = 'DEVOLUCAO_CLIENTE'")
                .setParameter("quando", hoje.minusDays(diasAtras).atStartOfDay()).executeUpdate();
    }
}
