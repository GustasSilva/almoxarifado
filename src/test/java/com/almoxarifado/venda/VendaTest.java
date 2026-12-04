package com.almoxarifado.venda;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.repository.ClienteRepository;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.repository.MovimentacaoRepository;
import com.almoxarifado.movimentacao.service.MovimentacaoService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.documento.ChaveAcesso;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.venda.dto.*;
import com.almoxarifado.venda.entity.DocumentoVenda;
import com.almoxarifado.venda.entity.FormaPagamento;
import com.almoxarifado.venda.entity.StatusVenda;
import com.almoxarifado.venda.repository.VendaRepository;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class VendaTest {

    static final String CNPJ_LOJA = "11222333000181";
    static final String CNPJ_OUTRO = "11444777000161";

    @Autowired MockMvc mvc;
    @Autowired VendaService service;
    @Autowired VendaRepository vendaRepository;
    @Autowired MovimentacaoService movimentacaoService;
    @Autowired MovimentacaoRepository movimentacaoRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired ClienteRepository clienteRepository;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired com.almoxarifado.financeiro.service.CaixaService caixaService;

    private Produto cimento;
    private Produto areia;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        caixaService.abrir(BigDecimal.ZERO);
        var empresa = new Empresa();
        empresa.setRazaoSocial("Loja Teste");
        empresa.setCnpj(CNPJ_LOJA);
        empresa.setRegime(RegimeTributario.MEI);
        empresa.setDataInicioAtividade(LocalDate.of(2027, 2, 1));
        empresaRepository.saveAndFlush(empresa);
        cimento = produto("VEN-CIM", "7890000000017", "10", "30.00");
        areia = produto("VEN-ARE", null, "20", "2.50");
    }

    // ---------- o fluxo completo, com o estoque em cada etapa ----------

    @Test
    void balcaoBaixaNaHoraSemPassarPelaReserva() {
        var venda = service.venderNoBalcao(new BalcaoRequest(pedido(null, FormaPagamento.PIX, item(cimento, "3", "42.90")), null));

        assertThat(venda.status()).isEqualTo(StatusVenda.ENTREGUE);
        assertThat(venda.balcao()).isTrue();
        assertThat(venda.documento()).isEqualTo(DocumentoVenda.SEM_NOTA);
        assertThat(venda.total()).isEqualByComparingTo("128.70");
        assertSaldos(cimento, "7", "0");

        var movs = movimentacaoRepository.findAll().stream().filter(m -> venda.id().equals(m.getVendaId())).toList();
        assertThat(movs).hasSize(1);
        assertThat(movs.get(0).getTipo()).isEqualTo(TipoMovimentacao.SAIDA);
        assertThat(movs.get(0).getMotivo()).isEqualTo(MotivoMovimentacao.VENDA);
        assertThat(movs.get(0).getNumeroDocumento()).isEqualTo("Venda " + venda.numero());
    }

    @Test
    void orcamentoVaiAteOFimComOEstoqueCertoEmCadaEtapa() {
        var orcamento = service.criarOrcamento(pedido(null, FormaPagamento.DINHEIRO,
                item(cimento, "4", "42.90"), item(areia, "5", "4.00")));
        assertThat(orcamento.status()).isEqualTo(StatusVenda.ORCAMENTO);
        assertThat(orcamento.validoAte()).isEqualTo(LocalDate.now().plusDays(10));
        assertSaldos(cimento, "10", "0");

        service.confirmar(orcamento.id());
        assertSaldos(cimento, "10", "4");
        assertSaldos(areia, "20", "5");

        var faturada = service.faturar(orcamento.id(), new FaturamentoRequest(null));
        assertThat(faturada.status()).isEqualTo(StatusVenda.FATURADA);
        assertSaldos(cimento, "6", "0");
        assertSaldos(areia, "15", "0");

        assertThat(service.entregar(orcamento.id()).status()).isEqualTo(StatusVenda.ENTREGUE);
        assertSaldos(cimento, "6", "0");

        var itemCimento = faturada.itens().get(0);
        var devolvida = service.devolver(orcamento.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(itemCimento.id(), new BigDecimal("1"))), "Sobrou na obra"));
        assertSaldos(cimento, "7", "0");
        assertThat(devolvida.itens().get(0).quantidadeDevolvida()).isEqualByComparingTo("1");
        assertThat(devolvida.valorDevolvido()).isEqualByComparingTo("42.90");
    }

    @Test
    void guardaOCustoDoFaturamentoParaAMargem() {
        var venda = service.venderNoBalcao(new BalcaoRequest(pedido(null, FormaPagamento.DINHEIRO, item(areia, "2", "4.00")), null));

        var item = vendaRepository.findById(venda.id()).orElseThrow().getItens().get(0);
        assertThat(item.getCustoUnitario()).isEqualByComparingTo("2.50");
        assertThat(item.getValorTotal()).isEqualByComparingTo("8.00");
    }

    @Test
    void reservaImpedeVenderOQueJaEstaSeparado() {
        var obra = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "8", "40")));
        service.confirmar(obra.id());

        assertThatThrownBy(() -> service.venderNoBalcao(new BalcaoRequest(pedido(null, FormaPagamento.PIX, item(cimento, "3", "42.90")), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("disponível 2")
                .hasMessageContaining("8 reservado");

        var balcao = service.venderNoBalcao(new BalcaoRequest(pedido(null, FormaPagamento.PIX, item(cimento, "2", "42.90")), null));
        assertThat(balcao.numero()).as("venda recusada não gasta número").isEqualTo(obra.numero() + 1);
        assertSaldos(cimento, "8", "8");

        var outro = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "1", "40")));
        assertThatThrownBy(() -> service.confirmar(outro.id())).hasMessageContaining("disponível 0");
    }

    @Test
    void itemRepetidoNoPedidoSomaNaReserva() {
        var venda = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "6", "40"), item(cimento, "5", "40")));

        assertThatThrownBy(() -> service.confirmar(venda.id())).hasMessageContaining("pedido 11");
        assertSaldos(cimento, "10", "0");
    }

    @Test
    void cancelarPedidoDevolveAReservaEFaturadaNaoCancela() {
        var pedido = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "4", "40")));
        service.confirmar(pedido.id());
        assertThat(service.cancelar(pedido.id()).status()).isEqualTo(StatusVenda.CANCELADA);
        assertSaldos(cimento, "10", "0");
        assertThatThrownBy(() -> service.confirmar(pedido.id())).hasMessageContaining("Só um orçamento");

        var balcao = service.venderNoBalcao(new BalcaoRequest(pedido(null, FormaPagamento.PIX, item(cimento, "1", "40")), null));
        assertThatThrownBy(() -> service.cancelar(balcao.id())).hasMessageContaining("devolução");
        assertSaldos(cimento, "9", "0");
    }

    @Test
    void faturarExigePedidoConfirmadoEBaixaUmaVezSo() {
        var venda = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "2", "40")));
        assertThatThrownBy(() -> service.faturar(venda.id(), null)).hasMessageContaining("Confirme");

        service.confirmar(venda.id());
        service.faturar(venda.id(), null);
        assertThatThrownBy(() -> service.faturar(venda.id(), null)).isInstanceOf(BusinessException.class);
        assertSaldos(cimento, "8", "0");
    }

    @Test
    void soOrcamentoPodeSerAlterado() {
        var venda = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "2", "40")));
        var alterada = service.atualizarOrcamento(venda.id(),
                new VendaRequest(null, FormaPagamento.DINHEIRO, null, new BigDecimal("5"), null, "Retira amanhã",
                        List.of(item(areia, "10", "4.00"))));
        assertThat(alterada.itens()).hasSize(1);
        assertThat(alterada.subtotal()).isEqualByComparingTo("40.00");
        assertThat(alterada.total()).isEqualByComparingTo("35.00");
        assertThat(alterada.numero()).isEqualTo(venda.numero());

        service.confirmar(venda.id());
        assertThatThrownBy(() -> service.atualizarOrcamento(venda.id(), pedido(null, FormaPagamento.PIX, item(cimento, "1", "40"))))
                .hasMessageContaining("Só o orçamento");
    }

    @Test
    void descontoMaiorQueOsItensERecusado() {
        assertThatThrownBy(() -> service.criarOrcamento(new VendaRequest(null, FormaPagamento.PIX, null,
                new BigDecimal("100"), null, null, List.of(item(cimento, "1", "40")))))
                .hasMessageContaining("desconto");
    }

    // ---------- nota e pagamento ----------

    @Test
    void notaEmitidaForaDoSistemaEntraPelaChave() {
        String chave = chave(CNPJ_LOJA, "65", 15);
        var venda = confirmada(null, item(cimento, "2", "40"));
        var faturada = service.faturar(venda, new FaturamentoRequest(formatar(chave)));

        assertThat(faturada.documento()).isEqualTo(DocumentoVenda.NOTA_EXTERNA);
        assertThat(faturada.chaveNota()).isEqualTo(chave);
        assertSaldos(cimento, "8", "0");

        var outra = confirmada(null, item(cimento, "1", "40"));
        assertThatThrownBy(() -> service.faturar(outra, new FaturamentoRequest(chave))).hasMessageContaining("já está na venda");
        assertThatThrownBy(() -> service.faturar(outra, new FaturamentoRequest(chave(CNPJ_OUTRO, "55", 1)))).hasMessageContaining("CNPJ da chave");
        assertThatThrownBy(() -> service.faturar(outra, new FaturamentoRequest(chave(CNPJ_LOJA, "57", 1)))).hasMessageContaining("NF-e nem de NFC-e");
        String errada = chave.substring(0, 43) + ((chave.charAt(43) - '0' + 1) % 10);
        assertThatThrownBy(() -> service.faturar(outra, new FaturamentoRequest(errada))).hasMessageContaining("inválida");
        assertSaldos(cimento, "8", "1");
    }

    @Test
    void vendaParaCnpjNaoSaiSemNota() {
        var empresaCliente = cliente("Construtora Teste", CNPJ_OUTRO, 0);
        var venda = confirmada(empresaCliente.getId(), item(cimento, "3", "40"));

        assertThatThrownBy(() -> service.faturar(venda, new FaturamentoRequest(" ")))
                .hasMessageContaining("CNPJ precisa de nota");
        assertSaldos(cimento, "10", "3");

        service.faturar(venda, new FaturamentoRequest(chave(CNPJ_LOJA, "55", 7)));
        assertSaldos(cimento, "7", "0");
    }

    @Test
    void notaPedidaDepoisDoBalcaoNaoMexeNoEstoque() {
        var venda = service.venderNoBalcao(new BalcaoRequest(pedido(null, FormaPagamento.DINHEIRO, item(cimento, "1", "40")), null));
        var comNota = service.informarNota(venda.id(), new FaturamentoRequest(chave(CNPJ_LOJA, "65", 33)));

        assertThat(comNota.documento()).isEqualTo(DocumentoVenda.NOTA_EXTERNA);
        assertSaldos(cimento, "9", "0");
        assertThatThrownBy(() -> service.informarNota(venda.id(), new FaturamentoRequest(chave(CNPJ_LOJA, "65", 34))))
                .hasMessageContaining("já tem a nota");
    }

    @Test
    void aPrazoSoParaClienteCadastrado() {
        assertThatThrownBy(() -> service.criarOrcamento(pedido(null, FormaPagamento.PRAZO, item(cimento, "1", "40"))))
                .hasMessageContaining("cliente cadastrado");

        var semPrazo = cliente("Maria", "52998224725", 0);
        assertThatThrownBy(() -> service.criarOrcamento(pedido(semPrazo.getId(), FormaPagamento.PRAZO, item(cimento, "1", "40"))))
                .hasMessageContaining("prazo");

        var comPrazo = cliente("João", "11144477735", 30);
        var venda = service.criarOrcamento(pedido(comPrazo.getId(), FormaPagamento.PRAZO, item(cimento, "1", "40")));
        assertThat(venda.prazoDias()).isEqualTo(30);
        assertThat(venda.cliente().nome()).isEqualTo("João");

        var avista = service.criarOrcamento(pedido(comPrazo.getId(), FormaPagamento.PIX, item(cimento, "1", "40")));
        assertThat(avista.prazoDias()).isNull();
    }

    // ---------- devolução ----------

    @Test
    void devolucaoNaoPassaDoQueFoiVendido() {
        var venda = service.venderNoBalcao(new BalcaoRequest(pedido(null, FormaPagamento.PIX, item(areia, "5", "4")), null));
        Long itemId = venda.itens().get(0).id();

        service.devolver(venda.id(), new DevolucaoRequest(List.of(new DevolucaoRequest.Item(itemId, new BigDecimal("3"))), null));
        assertThatThrownBy(() -> service.devolver(venda.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(itemId, new BigDecimal("3"))), null)))
                .hasMessageContaining("só falta devolver 2");
        assertSaldos(areia, "18", "0");

        var orcamento = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(areia, "1", "4")));
        assertThatThrownBy(() -> service.devolver(orcamento.id(), new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(orcamento.itens().get(0).id(), BigDecimal.ONE)), null)))
                .hasMessageContaining("faturado");
    }

    // ---------- o resto do estoque respeita a reserva ----------

    @Test
    void movimentacaoManualNaoVendeNemPegaOReservado() {
        assertThatThrownBy(() -> movimentacaoService.registrar(new MovimentacaoRequest(TipoMovimentacao.SAIDA,
                MotivoMovimentacao.VENDA, cimento.getId(), BigDecimal.ONE, null, null, null, null)))
                .hasMessageContaining("tela de Vendas");

        service.confirmar(service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "7", "40"))).id());
        assertThatThrownBy(() -> movimentacaoService.registrar(new MovimentacaoRequest(TipoMovimentacao.SAIDA,
                MotivoMovimentacao.PERDA, cimento.getId(), new BigDecimal("4"), null, null, null, null)))
                .hasMessageContaining("Só 3 disponível");

        movimentacaoService.registrar(new MovimentacaoRequest(TipoMovimentacao.SAIDA,
                MotivoMovimentacao.PERDA, cimento.getId(), new BigDecimal("3"), null, null, null, null));
        assertSaldos(cimento, "7", "7");
    }

    @Test
    void chaveAceitaCnpjAlfanumerico() {
        String base = "52" + "2707" + "12ABC34501DE35" + "65" + "001" + "000000001" + "1" + "12345678";
        String chave = base + ChaveAcesso.digito(base);
        assertThat(ChaveAcesso.valida(chave)).isTrue();
        assertThat(ChaveAcesso.valida(chave.toLowerCase())).isFalse();
        assertThat(ChaveAcesso.normalizar(" 5227 07" + chave.substring(6).toLowerCase())).isEqualTo(chave);
    }

    // ---------- API ----------

    @Test
    void apiDoBalcaoLeitorEPdf() throws Exception {
        // Antes do primeiro mvc.perform: a requisição limpa o usuário do contexto ao terminar
        var orcamento = service.criarOrcamento(pedido(null, FormaPagamento.PIX, item(cimento, "1", "40")));

        mvc.perform(get("/api/produtos/leitura/7890000000017")).andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("VEN-CIM"))
                .andExpect(jsonPath("$.estoqueDisponivel").value(10));
        mvc.perform(get("/api/produtos/leitura/VEN-ARE")).andExpect(jsonPath("$.nome").value("VEN-ARE"));
        mvc.perform(get("/api/produtos/leitura/000")).andExpect(status().isNotFound());

        mvc.perform(post("/api/vendas/balcao").contentType(MediaType.APPLICATION_JSON).content("""
                        {"venda":{"formaPagamento":"DINHEIRO","itens":[{"produtoId":%d,"quantidade":2,"precoUnitario":42.9}]}}
                        """.formatted(cimento.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ENTREGUE"))
                .andExpect(jsonPath("$.total").value(85.8));

        mvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("""
                        {"formaPagamento":"PIX","itens":[]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.itens").value("Inclua ao menos um item"));

        mvc.perform(get("/api/vendas/{id}/pdf", orcamento.id()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"orcamento-" + orcamento.numero() + ".pdf\""));
        mvc.perform(post("/api/vendas/{id}/confirmar", orcamento.id()))
                .andExpect(jsonPath("$.status").value("CONFIRMADA"));
        mvc.perform(get("/api/vendas/{id}/pdf", orcamento.id()))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"pedido-" + orcamento.numero() + ".pdf\""));

        mvc.perform(get("/api/vendas").param("status", "CONFIRMADA"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].quantidadeItens").value(1));
    }

    @Test
    @WithMockUser(username = "estoque@teste.com", roles = "VISUALIZADOR")
    void visualizadorNaoVende() throws Exception {
        mvc.perform(post("/api/vendas/balcao").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    // ---------- apoio ----------

    private Long confirmada(Long clienteId, VendaRequest.Item... itens) {
        var venda = service.criarOrcamento(pedido(clienteId, FormaPagamento.PIX, itens));
        service.confirmar(venda.id());
        return venda.id();
    }

    private static VendaRequest pedido(Long clienteId, FormaPagamento forma, VendaRequest.Item... itens) {
        return new VendaRequest(clienteId, forma, null, null, null, null, List.of(itens));
    }

    private static VendaRequest.Item item(Produto produto, String quantidade, String preco) {
        return new VendaRequest.Item(produto.getId(), new BigDecimal(quantidade), new BigDecimal(preco));
    }

    private Produto produto(String codigo, String gtin, String saldo, String custo) {
        return produtoRepository.saveAndFlush(Produto.builder()
                .codigo(codigo).nome(codigo).gtin(gtin).unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal(saldo)).precoCusto(new BigDecimal(custo))
                .build());
    }

    private Cliente cliente(String nome, String documento, int prazo) {
        var c = new Cliente();
        c.setNome(nome);
        c.setCpfCnpj(documento);
        c.setPrazoDias(prazo);
        return clienteRepository.saveAndFlush(c);
    }

    private void assertSaldos(Produto produto, String fisico, String reservado) {
        var p = produtoRepository.findById(produto.getId()).orElseThrow();
        assertThat(p.getEstoqueAtual()).as("físico de " + p.getCodigo()).isEqualByComparingTo(fisico);
        assertThat(p.getEstoqueReservado()).as("reservado de " + p.getCodigo()).isEqualByComparingTo(reservado);
    }

    static String chave(String cnpj, String modelo, int numero) {
        String base = "52" + "2702" + cnpj + modelo + "001" + "%09d".formatted(numero) + "1" + "12345678";
        return base + ChaveAcesso.digito(base);
    }

    private static String formatar(String chave) {
        return chave.replaceAll("(.{4})", "$1 ").trim();
    }
}
