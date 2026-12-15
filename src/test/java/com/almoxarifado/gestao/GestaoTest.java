package com.almoxarifado.gestao;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.financeiro.service.CaixaService;
import com.almoxarifado.fornecedor.entity.Fornecedor;
import com.almoxarifado.fornecedor.repository.FornecedorRepository;
import com.almoxarifado.gestao.dto.AnaliseProdutosResponse;
import com.almoxarifado.gestao.dto.AnaliseProdutosResponse.Classe;
import com.almoxarifado.gestao.dto.SugestaoCompraResponse;
import com.almoxarifado.gestao.dto.SugestaoCompraResponse.Motivo;
import com.almoxarifado.gestao.service.GestaoService;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.service.MovimentacaoService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.exception.BusinessException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class GestaoTest {

    @Autowired MockMvc mvc;
    @Autowired GestaoService gestao;
    @Autowired VendaService vendas;
    @Autowired CaixaService caixa;
    @Autowired MovimentacaoService movimentacoes;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired FornecedorRepository fornecedorRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired EntityManager em;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        caixa.abrir(BigDecimal.ZERO);
    }

    @Test
    void curvaAbcPelaReceitaAcumulada() {
        var furadeira = produto("FUR", "100", "60.00");
        var tinta = produto("TIN", "100", "10.00");
        var fita = produto("FIT", "100", "2.00");
        var prego = produto("PRE", "100", "1.00");
        vender(5, item(furadeira, "8", "100.00"), item(tinta, "6", "20.00"), item(fita, "10", "5.00"), item(prego, "15", "2.00"));
        // Fora do período: não conta
        vender(200, item(prego, "50", "100.00"));

        var analise = gestao.analise(LocalDate.now().minusDays(29), LocalDate.now());

        assertThat(analise.receita()).isEqualByComparingTo("1000.00");
        assertThat(analise.produtos()).extracting(AnaliseProdutosResponse.Item::codigo)
                .containsExactly("FUR", "TIN", "FIT", "PRE");
        // 800 | 920 | 970 | 1000: a furadeira sozinha fecha os 80%
        assertThat(analise.produtos()).extracting(AnaliseProdutosResponse.Item::classe)
                .containsExactly(Classe.A, Classe.B, Classe.B, Classe.C);
        assertThat(analise.produtos()).extracting(i -> i.acumulado().toPlainString())
                .containsExactly("80.0", "92.0", "97.0", "100.0");
        assertThat(item(analise, "FUR").participacao()).isEqualByComparingTo("80");
        assertThat(item(analise, "FUR").margem()).isEqualByComparingTo("320.00");
        assertThat(item(analise, "FUR").margemPercentual()).isEqualByComparingTo("40.0");
        // custo 480 + 60 + 20 + 15
        assertThat(analise.custo()).isEqualByComparingTo("575.00");
        assertThat(analise.margem()).isEqualByComparingTo("425.00");
        assertThat(analise.margemPercentual()).isEqualByComparingTo("42.5");
        assertThat(analise.receitaSemCusto()).isEqualByComparingTo("0");
        assertThat(analise.classes()).extracting(AnaliseProdutosResponse.ResumoClasse::produtos).containsExactly(1, 2, 1);
        assertThat(analise.classes().get(1).receita()).isEqualByComparingTo("170.00");
        assertThat(analise.classes().get(1).participacao()).isEqualByComparingTo("17.0");
        assertThat(analise.primeiraVenda()).isEqualTo(LocalDate.now().minusDays(200));
    }

    @Test
    void margemComDescontoRateadoDevolucaoECustoDaVenda() {
        var tinta = produto("TIN", "100", "10.00");
        var semCusto = produto("SEM", "100", null);
        var custoZero = produto("ZER", "100", "0.00");
        var venda = vender(10, "20.00", item(tinta, "8", "20.00"), item(semCusto, "4", "10.00"));
        vender(10, item(custoZero, "1", "50.00"));
        vendas.devolver(venda.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(venda.itens().getFirst().id(), new BigDecimal("2"))), null));
        // O custo muda depois: a margem continua com o custo do dia da venda
        comprar(tinta, "100", "30.00", null, 0);

        var analise = gestao.analise(null, null);

        // 200 com 10% de desconto: tinta 144 - 36 devolvidos, custo 80 - 20
        var item = item(analise, "TIN");
        assertThat(item.quantidade()).isEqualByComparingTo("6");
        assertThat(item.receita()).isEqualByComparingTo("108.00");
        assertThat(item.custo()).isEqualByComparingTo("60.00");
        assertThat(item.margem()).isEqualByComparingTo("48.00");
        assertThat(item.margemPercentual()).isEqualByComparingTo("44.4");
        for (String codigo : List.of("SEM", "ZER")) {
            assertThat(item(analise, codigo).custo()).isNull();
            assertThat(item(analise, codigo).margem()).isNull();
            assertThat(item(analise, codigo).margemPercentual()).isNull();
        }
        assertThat(analise.receita()).isEqualByComparingTo("194.00");
        assertThat(analise.receitaSemCusto()).isEqualByComparingTo("86.00");
        assertThat(analise.margem()).isEqualByComparingTo("48.00");
        assertThat(analise.margemPercentual()).isEqualByComparingTo("44.4");
    }

    @Test
    void devolucaoDeVendaAntigaFicaNegativaESemClasseA() {
        var tinta = produto("TIN", "100", "10.00");
        var prego = produto("PRE", "100", "1.00");
        var antiga = vender(60, item(tinta, "5", "20.00"));
        vender(3, item(prego, "10", "2.00"));
        vendas.devolver(antiga.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(antiga.itens().getFirst().id(), BigDecimal.ONE)), null));

        var analise = gestao.analise(LocalDate.now().minusDays(29), null);

        assertThat(analise.receita()).isEqualByComparingTo("0.00");
        assertThat(item(analise, "PRE").participacao()).isEqualByComparingTo("100");
        assertThat(item(analise, "PRE").classe()).isEqualTo(Classe.A);
        assertThat(item(analise, "TIN").receita()).isEqualByComparingTo("-20.00");
        assertThat(item(analise, "TIN").classe()).isEqualTo(Classe.C);
        assertThat(item(analise, "TIN").margemPercentual()).isNull();
        assertThat(item(analise, "TIN").giro()).isNull();
        assertThat(item(analise, "TIN").coberturaDias()).isNull();
    }

    @Test
    void giroPeloEstoqueMedioCoberturaEParados() {
        var tinta = produto("TIN", "0", null);
        var lixa = produto("LIX", "0", null);
        var nunca = produto("NUN", "0", null);
        produto("ZERADO", "0", "5.00");
        var inativo = produto("INA", "10", "5.00");
        inativo.setAtivo(false);
        produtoRepository.saveAndFlush(inativo);
        comprar(tinta, "100", "10.00", null, 120);
        comprar(lixa, "40", "3.00", null, 150);
        comprar(nunca, "10", "50.00", null, 150);
        vender(140, item(lixa, "10", "5.00"));
        // 100 em estoque por 45 dias e 20 nos outros 45: médio de 60
        vender(45, item(tinta, "80", "15.00"));

        var analise = gestao.analise(null, null);

        assertThat(analise.produtos()).hasSize(1);
        assertThat(item(analise, "TIN").giro()).isEqualByComparingTo("1.3");
        assertThat(item(analise, "TIN").disponivel()).isEqualByComparingTo("20");
        assertThat(item(analise, "TIN").coberturaDias()).isEqualTo(22);

        assertThat(analise.parados()).extracting(AnaliseProdutosResponse.Parado::codigo).containsExactly("NUN", "LIX");
        assertThat(analise.valorParado()).isEqualByComparingTo("590.00");
        assertThat(analise.parados().get(0).ultimaVenda()).isNull();
        assertThat(analise.parados().get(1).ultimaVenda()).isEqualTo(LocalDate.now().minusDays(140));
        assertThat(analise.parados().get(1).ultimaCompra()).isEqualTo(LocalDate.now().minusDays(150));

        // Em período passado, o estoque de hoje não diz quanto dura
        var passado = gestao.analise(LocalDate.now().minusDays(60), LocalDate.now().minusDays(30));
        assertThat(item(passado, "TIN").coberturaDias()).isNull();
        // 100 por 15 dias e 20 por 16: médio de 58,7
        assertThat(item(passado, "TIN").giro()).isEqualByComparingTo("1.4");
    }

    @Test
    void semVendasAAnaliseVemVazia() {
        var analise = gestao.analise(null, null);

        assertThat(analise.primeiraVenda()).isNull();
        assertThat(analise.produtos()).isEmpty();
        assertThat(analise.receita()).isEqualByComparingTo("0");
        assertThat(analise.margemPercentual()).isNull();
        assertThat(analise.classes()).hasSize(3);
        assertThatThrownBy(() -> gestao.analise(LocalDate.now(), LocalDate.now().minusDays(1)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("depois da final");
        assertThatThrownBy(() -> gestao.analise(LocalDate.now().plusDays(1), LocalDate.now().plusDays(2)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("não começou");
    }

    @Test
    void sugestaoRepoeOMinimoEAsVendasNaEmbalagemDeCompra() {
        var atacado = fornecedor("Atacado Teste", "11444777000161");
        var outro = fornecedor("Outro Teste", "11222333000181");
        var parafuso = produto("PAR", "0", null);
        parafuso.setUnidadeCompra(UnidadeMedida.CX);
        parafuso.setFatorConversao(new BigDecimal("100"));
        parafuso.setEstoqueMinimo(new BigDecimal("50"));
        comprar(parafuso, "200", "0.20", outro, 100);
        comprar(parafuso, "200", "0.30", atacado, 95);
        vender(20, item(parafuso, "180", "0.50"));
        vender(10, item(parafuso, "180", "0.50"));
        // Sem mínimo cadastrado, mas vendeu e acabou
        var fita = produto("FIT", "3", "4.00");
        vender(2, item(fita, "3", "8.00"));
        // Sem mínimo e sem venda: zerado não é falta
        produto("ZER", "0", "1.00");
        // No limite do mínimo: ainda não falta
        comMinimo(produto("LIM", "10", "1.00"), "10");
        var inativo = comMinimo(produto("INA", "0", "1.00"), "10");
        inativo.setAtivo(false);
        // Acima do mínimo: um vende 1 por dia e tem para 20, o outro tem para bem mais que o prazo
        var acabando = comMinimo(produto("ACA", "50", "2.00"), "5");
        var folgado = comMinimo(produto("FOL", "100", "2.00"), "5");
        vender(1, item(acabando, "30", "4.00"), item(folgado, "30", "4.00"));
        // Nunca comprado pelo sistema e sem preço de custo
        comMinimo(produto("NOV", "0", null), "5");
        // Estoque físico acima do mínimo, mas reservado para uma venda confirmada
        var reservado = comMinimo(produto("RES", "20", "7.00"), "10");
        reservado.setEstoqueReservado(new BigDecimal("15"));
        produtoRepository.flush();

        var sugestao = gestao.sugestaoDeCompra(30);

        assertThat(sugestao.itens()).extracting(SugestaoCompraResponse.Item::codigo)
                .containsExactly("PAR", "FIT", "NOV", "RES");
        // 360 em 90 dias = 4 por dia: 50 de mínimo + 120 - 40 em estoque = 130, ou 2 caixas
        var par = item(sugestao, "PAR");
        assertThat(par.motivo()).isEqualTo(Motivo.ABAIXO_DO_MINIMO);
        assertThat(par.disponivel()).isEqualByComparingTo("40");
        assertThat(par.vendaPorDia()).isEqualByComparingTo("4.00");
        // As duas telas dizem o mesmo
        assertThat(par.coberturaDias()).isEqualTo(10);
        assertThat(item(gestao.analise(null, null), "PAR").coberturaDias()).isEqualTo(10);
        assertThat(par.quantidadeCompra()).isEqualByComparingTo("2");
        assertThat(par.unidadeCompra()).isEqualTo("CX");
        assertThat(par.quantidade()).isEqualByComparingTo("200");
        assertThat(par.fornecedorNome()).isEqualTo("Atacado Teste");
        assertThat(par.ultimoPreco()).isEqualByComparingTo("0.30");
        assertThat(par.ultimaCompra()).isEqualTo(LocalDate.now().minusDays(95));
        assertThat(par.custoEstimado()).isEqualByComparingTo("60.00");

        // Produto novo: 3 vendidas divididas por 30 dias, não pelos 3 dias desde que entrou
        var fit = item(sugestao, "FIT");
        assertThat(fit.motivo()).isEqualTo(Motivo.ACABOU);
        assertThat(fit.vendaPorDia()).isEqualByComparingTo("0.10");
        assertThat(fit.quantidade()).isEqualByComparingTo("3");
        assertThat(fit.fornecedorNome()).isNull();
        assertThat(fit.custoEstimado()).isEqualByComparingTo("12.00");

        assertThat(item(sugestao, "NOV").quantidade()).isEqualByComparingTo("5");
        assertThat(item(sugestao, "NOV").custoEstimado()).isNull();
        assertThat(item(sugestao, "RES").disponivel()).isEqualByComparingTo("5");
        assertThat(item(sugestao, "RES").quantidade()).isEqualByComparingTo("5");
        assertThat(sugestao.itensSemPreco()).isEqualTo(1);
        assertThat(sugestao.custoEstimado()).isEqualByComparingTo("107.00");

        // Só avisa: fica fora da lista e da soma
        assertThat(sugestao.acabamAntes()).extracting(SugestaoCompraResponse.Item::codigo).containsExactly("ACA");
        var aviso = sugestao.acabamAntes().getFirst();
        assertThat(aviso.motivo()).isEqualTo(Motivo.ACABA_ANTES);
        assertThat(aviso.coberturaDias()).isEqualTo(20);
        assertThat(aviso.quantidade()).isEqualByComparingTo("15");
        // 70 em estoque a 1 por dia: em 70 dias ainda dá, em 71 falta
        assertThat(gestao.sugestaoDeCompra(70).acabamAntes()).hasSize(1);
        assertThat(gestao.sugestaoDeCompra(71).acabamAntes()).extracting(SugestaoCompraResponse.Item::codigo)
                .containsExactly("ACA", "FOL");

        // 50 + 4 x 60 - 40 = 250, ou 3 caixas
        assertThat(item(gestao.sugestaoDeCompra(60), "PAR").quantidadeCompra()).isEqualByComparingTo("3");
    }

    @Test
    @WithMockUser(username = "estoque@teste.com", roles = "VISUALIZADOR")
    void consultasPelaApi() throws Exception {
        var tinta = comMinimo(produto("TIN", "10", "10.00"), "20");
        produtoRepository.flush();
        vender(1, item(tinta, "2", "25.00"));

        mvc.perform(get("/api/gestao/produtos").param("inicio", LocalDate.now().minusDays(29).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receita").value(50.0))
                .andExpect(jsonPath("$.produtos[0].classe").value("A"))
                .andExpect(jsonPath("$.produtos[0].margemPercentual").value(60.0))
                .andExpect(jsonPath("$.produtos[0].unidade").value("UN"));
        mvc.perform(get("/api/gestao/sugestao-compra"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").value(30))
                .andExpect(jsonPath("$.itens[0].codigo").value("TIN"))
                .andExpect(jsonPath("$.itens[0].quantidade").value(14.0));
        mvc.perform(get("/api/gestao/sugestao-compra").param("dias", "0"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/gestao/produtos").param("inicio", "ontem"))
                .andExpect(status().isBadRequest());
    }

    // ---------- apoio ----------

    private Produto produto(String codigo, String estoque, String custo) {
        return produtoRepository.saveAndFlush(Produto.builder()
                .codigo(codigo).nome(codigo).unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal(estoque)).precoCusto(custo == null ? null : new BigDecimal(custo))
                .build());
    }

    private Produto comMinimo(Produto produto, String minimo) {
        produto.setEstoqueMinimo(new BigDecimal(minimo));
        return produto;
    }

    private Fornecedor fornecedor(String nome, String cnpj) {
        var fornecedor = new Fornecedor();
        fornecedor.setRazaoSocial(nome);
        fornecedor.setCnpj(cnpj);
        return fornecedorRepository.saveAndFlush(fornecedor);
    }

    private static VendaRequest.Item item(Produto produto, String quantidade, String preco) {
        return new VendaRequest.Item(produto.getId(), new BigDecimal(quantidade), new BigDecimal(preco));
    }

    private static AnaliseProdutosResponse.Item item(AnaliseProdutosResponse analise, String codigo) {
        return analise.produtos().stream().filter(i -> i.codigo().equals(codigo)).findFirst().orElseThrow();
    }

    private static SugestaoCompraResponse.Item item(SugestaoCompraResponse sugestao, String codigo) {
        return sugestao.itens().stream().filter(i -> i.codigo().equals(codigo)).findFirst().orElseThrow();
    }

    private VendaResponse vender(int diasAtras, VendaRequest.Item... itens) {
        return vender(diasAtras, null, itens);
    }

    private VendaResponse vender(int diasAtras, String desconto, VendaRequest.Item... itens) {
        var venda = vendas.venderNoBalcao(new BalcaoRequest(new VendaRequest(null, FormaPagamento.DINHEIRO, null,
                desconto == null ? null : new BigDecimal(desconto), null, null, List.of(itens)), null));
        em.flush();
        em.createNativeQuery("UPDATE vendas SET faturado_em = :quando, entregue_em = :quando WHERE id = :id")
                .setParameter("quando", quando(diasAtras)).setParameter("id", venda.id()).executeUpdate();
        em.createNativeQuery("UPDATE movimentacoes SET criado_em = :quando WHERE venda_id = :id")
                .setParameter("quando", quando(diasAtras)).setParameter("id", venda.id()).executeUpdate();
        return venda;
    }

    private void comprar(Produto produto, String quantidade, String preco, Fornecedor fornecedor, int diasAtras) {
        var mov = movimentacoes.registrar(new MovimentacaoRequest(TipoMovimentacao.ENTRADA, MotivoMovimentacao.COMPRA,
                produto.getId(), new BigDecimal(quantidade), new BigDecimal(preco),
                fornecedor == null ? null : fornecedor.getId(), null, null));
        em.flush();
        em.createNativeQuery("UPDATE movimentacoes SET criado_em = :quando WHERE id = :id")
                .setParameter("quando", quando(diasAtras)).setParameter("id", mov.id()).executeUpdate();
    }

    private static LocalDateTime quando(int diasAtras) {
        return LocalDate.now().minusDays(diasAtras).atStartOfDay();
    }
}
