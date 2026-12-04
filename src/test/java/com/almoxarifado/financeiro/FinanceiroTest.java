package com.almoxarifado.financeiro;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.repository.ClienteRepository;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.financeiro.dto.BaixaRequest;
import com.almoxarifado.financeiro.dto.CaixaResponse;
import com.almoxarifado.financeiro.dto.TituloRequest;
import com.almoxarifado.financeiro.entity.*;
import com.almoxarifado.financeiro.repository.CaixaMovimentoRepository;
import com.almoxarifado.financeiro.service.CaixaService;
import com.almoxarifado.financeiro.service.TituloService;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class FinanceiroTest {

    @Autowired MockMvc mvc;
    @Autowired CaixaService caixa;
    @Autowired TituloService titulos;
    @Autowired VendaService vendas;
    @Autowired CaixaMovimentoRepository movimentoRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired ClienteRepository clienteRepository;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired UsuarioRepository usuarioRepository;

    private Produto cimento;
    private Produto areia;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        var empresa = new Empresa();
        empresa.setRazaoSocial("Loja Teste");
        empresa.setCnpj("11222333000181");
        empresa.setRegime(RegimeTributario.MEI);
        empresa.setDataInicioAtividade(LocalDate.of(2027, 2, 1));
        empresaRepository.saveAndFlush(empresa);
        cimento = produto("FIN-CIM", "50");
        areia = produto("FIN-ARE", "50");
    }

    // ---------- caixa ----------

    @Test
    void caixaConfereODinheiroDaGavetaNoFechamento() {
        caixa.abrir(new BigDecimal("100"));
        assertThatThrownBy(() -> caixa.abrir(BigDecimal.ZERO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("já está aberto");

        balcao(FormaPagamento.DINHEIRO, null, item(cimento, "1", "50.00"));
        balcao(FormaPagamento.PIX, null, item(areia, "3", "10.00"));
        caixa.suprimento(new BigDecimal("20"), null);
        caixa.sangria(new BigDecimal("40"), "Depósito no banco");
        assertThatThrownBy(() -> caixa.sangria(new BigDecimal("1000"), null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Na gaveta só deve ter R$ 130,00");

        CaixaResponse aberto = caixa.atual().orElseThrow();
        assertThat(aberto.dinheiroEsperado()).isEqualByComparingTo("130.00");
        assertThat(aberto.totalPorMeio().get(MeioPagamento.PIX)).isEqualByComparingTo("30.00");
        assertThat(aberto.totalPorMeio().get(MeioPagamento.DINHEIRO)).isEqualByComparingTo("30.00");
        assertThat(aberto.movimentos()).hasSize(4);
        assertThat(aberto.movimentos().getFirst().descricao()).isEqualTo("Depósito no banco");

        CaixaResponse fechado = caixa.fechar(new BigDecimal("125"), "Faltou troco");
        assertThat(fechado.status()).isEqualTo(StatusCaixa.FECHADO);
        assertThat(fechado.dinheiroEsperado()).isEqualByComparingTo("130.00");
        assertThat(fechado.diferenca()).isEqualByComparingTo("-5.00");
        assertThat(caixa.atual()).isEmpty();
        assertThat(caixa.abrir(BigDecimal.ZERO).status()).isEqualTo(StatusCaixa.ABERTO);
    }

    @Test
    void vendaAVistaEDevolucaoPedemCaixaAberto() {
        assertThatThrownBy(() -> balcao(FormaPagamento.DINHEIRO, null, item(cimento, "1", "50.00")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Abra o caixa");
        assertThat(saldo(cimento)).isEqualByComparingTo("50");

        caixa.abrir(BigDecimal.ZERO);
        var venda = balcao(FormaPagamento.DEBITO, null, item(cimento, "1", "50.00"));
        caixa.fechar(BigDecimal.ZERO, null);
        assertThatThrownBy(() -> devolver(venda, 0, "1"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Abra o caixa");
    }

    @Test
    void devolucaoAVistaVoltaOValorComODescontoRateado() {
        caixa.abrir(BigDecimal.ZERO);
        var request = new VendaRequest(null, FormaPagamento.PIX, null, new BigDecimal("10.00"), null, null,
                List.of(item(cimento, "2", "50.00")));
        var venda = vendas.venderNoBalcao(new BalcaoRequest(request, null));
        assertThat(venda.total()).isEqualByComparingTo("90.00");

        var devolvida = devolver(venda, 0, "1");

        assertThat(devolvida.valorDevolvido()).isEqualByComparingTo("45.00");
        var movimentos = movimentoRepository.findByVendaIdOrderById(venda.id());
        assertThat(movimentos).extracting(CaixaMovimento::getTipo)
                .containsExactly(TipoMovimentoCaixa.VENDA, TipoMovimentoCaixa.DEVOLUCAO);
        assertThat(movimentos.get(1).getValor()).isEqualByComparingTo("-45.00");
        assertThat(movimentos.get(1).getMeio()).isEqualTo(MeioPagamento.PIX);
    }

    // ---------- venda a prazo ----------

    @Test
    void vendaAPrazoViraParcelasEORecebimentoEntraNoCaixa() {
        var cliente = cliente("Construtora Exemplo", 30, "0");
        var venda = balcao(FormaPagamento.PRAZO, cliente.getId(), 3, item(cimento, "2", "50.00"));
        assertThat(venda.parcelas()).isEqualTo(3);
        assertThat(movimentoRepository.findByVendaIdOrderById(venda.id())).isEmpty();

        var parcelas = titulos.daVenda(venda.id());
        assertThat(parcelas).extracting(p -> p.valor().toPlainString()).containsExactly("33.34", "33.33", "33.33");
        assertThat(parcelas).extracting(p -> p.vencimento()).containsExactly(
                LocalDate.now().plusDays(30), LocalDate.now().plusDays(60), LocalDate.now().plusDays(90));
        assertThat(parcelas.getFirst().tipo()).isEqualTo(TipoTitulo.RECEBER);
        assertThat(parcelas.getFirst().clienteNome()).isEqualTo("Construtora Exemplo");

        Long primeira = parcelas.getFirst().id();
        assertThatThrownBy(() -> titulos.baixar(primeira, baixa("20.00", null, MeioPagamento.PIX)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Abra o caixa");
        // boleto e transferência são do banco: não pedem caixa
        var parcial = titulos.baixar(primeira, baixa("10.00", null, MeioPagamento.TRANSFERENCIA));
        assertThat(parcial.saldo()).isEqualByComparingTo("23.34");
        assertThat(parcial.status()).isEqualTo(StatusTitulo.ABERTO);

        caixa.abrir(BigDecimal.ZERO);
        assertThatThrownBy(() -> titulos.baixar(primeira, baixa("30.00", null, MeioPagamento.PIX)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("saldo da conta, que é R$ 23,34");
        var paga = titulos.baixar(primeira, baixa("23.34", "1.50", MeioPagamento.DINHEIRO));
        assertThat(paga.status()).isEqualTo(StatusTitulo.PAGO);
        assertThat(paga.quitadoEm()).isEqualTo(LocalDate.now());
        assertThat(caixa.atual().orElseThrow().dinheiroEsperado()).isEqualByComparingTo("24.84");
        assertThat(caixa.atual().orElseThrow().movimentos().getFirst().descricao()).isEqualTo("Venda nº %d (parcela 1/3)".formatted(venda.numero()));

        var estornada = titulos.estornarBaixa(primeira, paga.baixas().get(1).id());
        assertThat(estornada.status()).isEqualTo(StatusTitulo.ABERTO);
        assertThat(estornada.saldo()).isEqualByComparingTo("23.34");
        assertThat(caixa.atual().orElseThrow().dinheiroEsperado()).isEqualByComparingTo("0.00");
        assertThatThrownBy(() -> titulos.estornarBaixa(primeira, paga.baixas().get(1).id()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("já foi estornado");
        assertThatThrownBy(() -> titulos.cancelar(primeira))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Parcela de venda");
    }

    @Test
    void creditoBarraClienteComParcelaVencidaEOQuePassaDoLimite() {
        var cliente = cliente("Serralheria Exemplo", 30, "150.00");
        balcao(FormaPagamento.PRAZO, cliente.getId(), 1, item(cimento, "2", "50.00"));

        assertThatThrownBy(() -> balcao(FormaPagamento.PRAZO, cliente.getId(), 1, item(areia, "6", "10.00")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("limite de crédito")
                .hasMessageContaining("em aberto R$ 100,00");
        // o pedido também para na confirmação
        var orcamento = vendas.criarOrcamento(new VendaRequest(cliente.getId(), FormaPagamento.PRAZO, null, null, null, null,
                List.of(item(areia, "6", "10.00")), 2));
        assertThatThrownBy(() -> vendas.confirmar(orcamento.id()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("limite de crédito");

        var semLimite = cliente("Pedreiro Exemplo", 15, "0");
        titulos.criar(new TituloRequest(TipoTitulo.RECEBER, "Saldo antigo", semLimite.getId(), null, null,
                LocalDate.now().minusDays(3), new BigDecimal("20.00")));
        assertThatThrownBy(() -> balcao(FormaPagamento.PRAZO, semLimite.getId(), 1, item(areia, "1", "10.00")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("parcela vencida desde");
    }

    @Test
    void devolucaoAPrazoAbateDasParcelasEOQueJaFoiPagoSaiDoCaixa() {
        var cliente = cliente("Construtora Exemplo", 30, "0");
        var venda = balcao(FormaPagamento.PRAZO, cliente.getId(), 2, item(cimento, "1", "20.00"), item(areia, "8", "10.00"));
        var parcelas = titulos.daVenda(venda.id());
        caixa.abrir(new BigDecimal("50"));
        titulos.baixar(parcelas.get(0).id(), baixa("50.00", null, MeioPagamento.DINHEIRO));

        devolver(venda, 1, "8");

        var depois = titulos.daVenda(venda.id());
        assertThat(depois.get(1).status()).isEqualTo(StatusTitulo.PAGO);
        assertThat(depois.get(1).baixas()).singleElement().satisfies(b -> {
            assertThat(b.tipo()).isEqualTo(TipoBaixa.DEVOLUCAO);
            assertThat(b.valor()).isEqualByComparingTo("50.00");
        });
        var movimentos = movimentoRepository.findByVendaIdOrderById(venda.id());
        assertThat(movimentos.getLast().getTipo()).isEqualTo(TipoMovimentoCaixa.DEVOLUCAO);
        assertThat(movimentos.getLast().getValor()).isEqualByComparingTo("-30.00");
        assertThat(caixa.atual().orElseThrow().dinheiroEsperado()).isEqualByComparingTo("70.00");
    }

    // ---------- contas lançadas à mão ----------

    @Test
    void contaAPagarEmDinheiroSaiDaGavetaENoBoletoNao() {
        var aluguel = titulos.criar(new TituloRequest(TipoTitulo.PAGAR, "Aluguel de março", null, null, null,
                LocalDate.now().plusDays(5), new BigDecimal("200.00")));
        assertThatThrownBy(() -> titulos.baixar(aluguel.id(), baixa("200.00", null, MeioPagamento.DINHEIRO)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Abra o caixa para pagar");
        assertThat(titulos.baixar(aluguel.id(), baixa("200.00", null, MeioPagamento.BOLETO)).status())
                .isEqualTo(StatusTitulo.PAGO);
        assertThatThrownBy(() -> titulos.cancelar(aluguel.id()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Só conta em aberto");

        var energia = titulos.criar(new TituloRequest(TipoTitulo.PAGAR, "Energia", null, null, "FAT-1",
                LocalDate.now().plusDays(10), new BigDecimal("80.00")));
        caixa.abrir(new BigDecimal("100"));
        titulos.baixar(energia.id(), baixa("75.00", null, MeioPagamento.DINHEIRO, "5.00"));
        assertThat(titulos.buscar(energia.id()).status()).isEqualTo(StatusTitulo.PAGO);
        assertThat(caixa.atual().orElseThrow().dinheiroEsperado()).isEqualByComparingTo("25.00");

        var outra = titulos.criar(new TituloRequest(TipoTitulo.PAGAR, "Internet", null, null, null,
                LocalDate.now(), new BigDecimal("90.00")));
        var alterada = titulos.atualizar(outra.id(), new TituloRequest(TipoTitulo.PAGAR, "Internet de março", null, null, null,
                LocalDate.now().plusDays(2), new BigDecimal("99.90")));
        assertThat(alterada.valor()).isEqualByComparingTo("99.90");
        assertThat(titulos.cancelar(outra.id()).status()).isEqualTo(StatusTitulo.CANCELADO);
    }

    @Test
    void apiDoCaixaEDasContas() throws Exception {
        mvc.perform(get("/api/caixa/atual")).andExpect(status().isOk()).andExpect(jsonPath("$.caixa").doesNotExist());
        mvc.perform(post("/api/caixa/abrir").contentType(MediaType.APPLICATION_JSON).content("{\"valorInicial\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.valorInicial").value("O troco não pode ser negativo"));
        mvc.perform(post("/api/caixa/abrir").contentType(MediaType.APPLICATION_JSON).content("{\"valorInicial\":50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABERTO"))
                .andExpect(jsonPath("$.dinheiroEsperado").value(50.0));
        mvc.perform(post("/api/caixa/sangria").contentType(MediaType.APPLICATION_JSON).content("{\"valor\":80}"))
                .andExpect(status().isUnprocessableEntity());

        mvc.perform(post("/api/titulos").contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipo":"PAGAR","descricao":"DAS do MEI","vencimento":"%s","valor":81.05}
                        """.formatted(LocalDate.now().minusDays(1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vencido").value(true));
        mvc.perform(get("/api/titulos").param("tipo", "PAGAR").param("situacao", "VENCIDOS").param("busca", "das"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].saldo").value(81.05));
        mvc.perform(get("/api/titulos/resumo").param("tipo", "PAGAR"))
                .andExpect(jsonPath("$.vencido").value(81.05))
                .andExpect(jsonPath("$.emAberto").value(81.05));
        mvc.perform(get("/api/titulos").param("tipo", "PAGAR").param("situacao", "QUALQUER"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @WithMockUser(username = "estoque@teste.com", roles = "VISUALIZADOR")
    void visualizadorNaoMexeNoCaixa() throws Exception {
        mvc.perform(get("/api/caixa/atual")).andExpect(status().isOk());
        mvc.perform(post("/api/caixa/abrir").contentType(MediaType.APPLICATION_JSON).content("{\"valorInicial\":0}"))
                .andExpect(status().isForbidden());
    }

    // ---------- apoio ----------

    private VendaResponse balcao(FormaPagamento forma, Long clienteId, VendaRequest.Item... itens) {
        return balcao(forma, clienteId, null, itens);
    }

    private VendaResponse balcao(FormaPagamento forma, Long clienteId, Integer parcelas, VendaRequest.Item... itens) {
        return vendas.venderNoBalcao(new BalcaoRequest(
                new VendaRequest(clienteId, forma, null, null, null, null, List.of(itens), parcelas), null));
    }

    private VendaResponse devolver(VendaResponse venda, int indice, String quantidade) {
        return vendas.devolver(venda.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(venda.itens().get(indice).id(), new BigDecimal(quantidade))), "Sobrou na obra"));
    }

    private static BaixaRequest baixa(String valor, String juros, MeioPagamento meio) {
        return baixa(valor, juros, meio, null);
    }

    private static BaixaRequest baixa(String valor, String juros, MeioPagamento meio, String desconto) {
        return new BaixaRequest(null, new BigDecimal(valor), juros == null ? null : new BigDecimal(juros),
                desconto == null ? null : new BigDecimal(desconto), meio, null);
    }

    private static VendaRequest.Item item(Produto produto, String quantidade, String preco) {
        return new VendaRequest.Item(produto.getId(), new BigDecimal(quantidade), new BigDecimal(preco));
    }

    private Produto produto(String codigo, String saldo) {
        return produtoRepository.saveAndFlush(Produto.builder()
                .codigo(codigo).nome(codigo).unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal(saldo)).precoCusto(new BigDecimal("5.00"))
                .build());
    }

    private Cliente cliente(String nome, int prazo, String limite) {
        var c = new Cliente();
        c.setNome(nome);
        c.setPrazoDias(prazo);
        c.setLimiteCredito(new BigDecimal(limite));
        return clienteRepository.saveAndFlush(c);
    }

    private BigDecimal saldo(Produto p) {
        return produtoRepository.findById(p.getId()).orElseThrow().getEstoqueAtual();
    }
}
