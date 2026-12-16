package com.almoxarifado.fiscal.nfe;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.entity.IndicadorIe;
import com.almoxarifado.cliente.repository.ClienteRepository;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.fiscal.nfe.dto.NotaFiscalResponse;
import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.fiscal.nfe.entity.StatusNotaFiscal;
import com.almoxarifado.fiscal.nfe.entity.TipoEvento;
import com.almoxarifado.fiscal.nfe.provedor.DadosNfe;
import com.almoxarifado.fiscal.nfe.provedor.ProvedorFiscal;
import com.almoxarifado.fiscal.nfe.provedor.SimuladorFiscal;
import com.almoxarifado.fiscal.nfe.repository.NotaFiscalRepository;
import com.almoxarifado.fiscal.nfe.service.NotaFiscalService;
import com.almoxarifado.fiscal.nfe.service.ProcessadorFiscal;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.repository.MovimentacaoRepository;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.documento.ChaveAcesso;
import com.almoxarifado.shared.endereco.Endereco;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.venda.dto.DevolucaoRequest;
import com.almoxarifado.venda.dto.FaturamentoRequest;
import com.almoxarifado.venda.dto.VendaRequest;
import com.almoxarifado.venda.entity.DocumentoVenda;
import com.almoxarifado.venda.entity.FormaPagamento;
import com.almoxarifado.venda.entity.StatusVenda;
import com.almoxarifado.venda.service.VendaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.almoxarifado.financeiro.dto.BaixaRequest;
import com.almoxarifado.financeiro.dto.TituloResponse;
import com.almoxarifado.financeiro.entity.MeioPagamento;
import com.almoxarifado.financeiro.entity.StatusTitulo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Emissão de NF-e de ponta a ponta, com o simulador no lugar da API e o worker rodado à mão. */
@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class NotaFiscalTest {

    static final String CNPJ_LOJA = "11222333000181";
    static final String CNPJ_CLIENTE = "11444777000161";

    @Autowired MockMvc mvc;
    @Autowired NotaFiscalService notas;
    @Autowired ProcessadorFiscal processador;
    @Autowired ProvedorFiscal provedor;
    @Autowired NotaFiscalRepository notaRepository;
    @Autowired VendaService vendas;
    @Autowired MovimentacaoRepository movimentacaoRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired ClienteRepository clienteRepository;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired com.almoxarifado.financeiro.service.CaixaService caixaService;
    @Autowired com.almoxarifado.financeiro.service.TituloService titulos;
    @Autowired com.almoxarifado.financeiro.repository.CaixaMovimentoRepository caixaMovimentoRepository;
    @Autowired ObjectMapper json;

    private Empresa empresa;
    private Produto cimento;
    private Produto areia;
    private Cliente construtora;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        caixaService.abrir(BigDecimal.ZERO);
        empresa = new Empresa();
        empresa.setRazaoSocial("Loja Teste");
        empresa.setCnpj(CNPJ_LOJA);
        empresa.setInscricaoEstadual("101234567");
        empresa.setRegime(RegimeTributario.MEI);
        empresa.setDataInicioAtividade(LocalDate.of(2027, 2, 1));
        empresa.setEndereco(endereco("Rua 1", "GO", "5208707"));
        empresa = empresaRepository.saveAndFlush(empresa);
        cimento = produto("NF-CIM", "25232910", "10");
        areia = produto("NF-ARE", "25051000", "20");
        construtora = cliente("Construtora Exemplo", CNPJ_CLIENTE, "compras@exemplo.com.br");
    }

    // ---------- venda ----------

    @Test
    void vendaComNfeSoBaixaOEstoqueNaAutorizacao() throws Exception {
        Long vendaId = confirmada(construtora, item(cimento, "4", "42.90"), item(areia, "5", "4.00"));

        var nota = notas.emitirVenda(vendaId);
        assertThat(nota.status()).isEqualTo(StatusNotaFiscal.PROCESSANDO);
        assertThat(nota.ambiente()).isEqualTo(AmbienteFiscal.SIMULACAO);
        assertThat(venda(vendaId).status()).isEqualTo(StatusVenda.CONFIRMADA);
        assertSaldos(cimento, "10", "4");

        // 1ª volta: envia; a API responde que está processando
        processador.rodarCiclo();
        assertThat(nota(nota.id()).status()).isEqualTo(StatusNotaFiscal.PROCESSANDO);
        assertSaldos(cimento, "10", "4");

        // 2ª volta: a consulta traz a autorização
        autorizar(nota.id());
        var autorizada = nota(nota.id());
        assertThat(autorizada.status()).isEqualTo(StatusNotaFiscal.AUTORIZADA);
        assertThat(ChaveAcesso.valida(autorizada.chave())).isTrue();
        assertThat(ChaveAcesso.cnpjEmitente(autorizada.chave())).isEqualTo(CNPJ_LOJA);
        assertThat(autorizada.numero()).isPositive();

        var venda = venda(vendaId);
        assertThat(venda.status()).isEqualTo(StatusVenda.FATURADA);
        assertThat(venda.documento()).isEqualTo(DocumentoVenda.NOTA_SISTEMA);
        assertThat(venda.chaveNota()).isEqualTo(autorizada.chave());
        assertSaldos(cimento, "6", "0");
        assertSaldos(areia, "15", "0");
        var movs = movimentacaoRepository.findAll().stream().filter(m -> vendaId.equals(m.getVendaId())).toList();
        assertThat(movs).hasSize(2).allMatch(m -> m.getMotivo() == MotivoMovimentacao.VENDA)
                .allMatch(m -> m.getUsuario().getEmail().equals("estoque@teste.com"));

        // 3ª volta: XML, DANFE e e-mail
        processador.rodarCiclo();
        var completa = nota(nota.id());
        assertThat(completa.temXml()).isTrue();
        assertThat(completa.temDanfe()).isTrue();
        assertThat(completa.protocolo()).hasSize(15);
        assertThat(completa.emailEnviadoEm()).isNotNull();
        assertThat(((SimuladorFiscal) provedor).emailsEnviados).contains("compras@exemplo.com.br");

        mvc.perform(get("/api/notas-fiscais/" + nota.id() + "/danfe"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
        mvc.perform(get("/api/notas-fiscais/" + nota.id() + "/xml"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(autorizada.chave())));
        mvc.perform(get("/api/notas-fiscais").param("vendaId", vendaId.toString()))
                .andExpect(jsonPath("$.content[0].chave").value(autorizada.chave()))
                .andExpect(jsonPath("$.content[0].vendaNumero").value(venda.numero()));
    }

    @Test
    void simuladorReiniciadoContinuaANumeracaoGravada() throws Exception {
        var nota = notas.emitirVenda(confirmada(construtora, item(cimento, "1", "42.90")));
        processador.rodarCiclo();
        autorizar(nota.id());
        var gravada = nota(nota.id());

        var reiniciado = new SimuladorFiscal(() -> notaRepository.ultimoNumero(AmbienteFiscal.SIMULACAO));
        var dados = json.readValue(notaRepository.findById(nota.id()).orElseThrow().getRequisicao(), DadosNfe.class);
        reiniciado.emitir(dados);
        var proxima = reiniciado.consultar(dados.referencia());

        assertThat(proxima.numero()).isEqualTo(gravada.numero() + 1);
        assertThat(proxima.chave()).isNotEqualTo(gravada.chave());
    }

    @Test
    void notaLevaRegraFiscalDoMeiDescontoRateadoEPagamento() throws Exception {
        var pedido = new VendaRequest(construtora.getId(), FormaPagamento.PRAZO, 28, new BigDecimal("10.00"), null, null,
                List.of(item(cimento, "3", "33.33"), item(areia, "1", "0.01")));
        var orcamento = vendas.criarOrcamento(pedido);
        vendas.confirmar(orcamento.id());

        var nota = notas.emitirVenda(orcamento.id());
        DadosNfe dados = json.readValue(notaRepository.findById(nota.id()).orElseThrow().getRequisicao(), DadosNfe.class);

        assertThat(dados.emitente().crt()).isEqualTo(4);
        assertThat(dados.tipoDocumento()).isEqualTo(1);
        assertThat(dados.finalidade()).isEqualTo(1);
        assertThat(dados.localDestino()).isEqualTo(1);
        assertThat(dados.destinatario().indicadorIe()).isEqualTo(9);
        assertThat(dados.itens()).allSatisfy(i -> {
            assertThat(i.cfop()).isEqualTo("5102");
            assertThat(i.csosn()).isEqualTo("102");
            assertThat(i.cstPisCofins()).isEqualTo("99");
        });
        // O desconto inteiro, dividido pelo valor de cada item
        assertThat(dados.itens().stream().map(DadosNfe.Item::valorDesconto).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("10.00");
        assertThat(dados.itens().get(0).valorDesconto()).isEqualByComparingTo("10.00");
        assertThat(dados.itens().get(1).valorDesconto()).isEqualByComparingTo("0.00");
        assertThat(dados.valorTotal()).isEqualByComparingTo("90.00");
        var pagamento = dados.pagamentos().get(0);
        assertThat(pagamento.indicador()).isEqualTo(1);
        assertThat(pagamento.forma()).isEqualTo("99");
        assertThat(pagamento.descricao()).isEqualTo("A prazo em 28 dias");
    }

    @Test
    void clienteDeOutroEstadoUsaCfopInterestadual() throws Exception {
        var fora = cliente("Obra em Brasília", "11222333000262", null);
        fora.setEndereco(endereco("Quadra 1", "DF", "5300108"));
        clienteRepository.saveAndFlush(fora);

        var nota = notas.emitirVenda(confirmada(fora, item(cimento, "1", "40.00")));
        DadosNfe dados = json.readValue(notaRepository.findById(nota.id()).orElseThrow().getRequisicao(), DadosNfe.class);
        assertThat(dados.localDestino()).isEqualTo(2);
        assertThat(dados.itens().get(0).cfop()).isEqualTo("6102");
    }

    @Test
    void cadastroIncompletoDizTudoQueFaltaDeUmaVez() {
        empresa.setInscricaoEstadual(null);
        empresaRepository.saveAndFlush(empresa);
        cimento.setNcm(null);
        produtoRepository.saveAndFlush(cimento);
        construtora.setEndereco(new Endereco("74000000", "Rua 2", null, null, "Centro", "Goiânia", null, "GO"));
        clienteRepository.saveAndFlush(construtora);
        Long vendaId = confirmada(construtora, item(cimento, "1", "40.00"));

        assertThatThrownBy(() -> notas.emitirVenda(vendaId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("inscrição estadual da empresa")
                .hasMessageContaining("endereço do cliente (número, código IBGE do município)")
                .hasMessageContaining("NCM de NF-CIM");
        assertThat(notaRepository.count()).isZero();
    }

    @Test
    void rejeitadaNaoMexeEmNadaEDaParaEmitirDeNovo() {
        var problema = cliente("REJEITAR Comércio", "11222333000343", null);
        Long vendaId = confirmada(problema, item(cimento, "2", "40.00"));

        var nota = notas.emitirVenda(vendaId);
        processador.rodarCiclo();
        var rejeitada = nota(nota.id());
        assertThat(rejeitada.status()).isEqualTo(StatusNotaFiscal.REJEITADA);
        assertThat(rejeitada.mensagem()).contains("Rejeição simulada");
        assertThat(venda(vendaId).status()).isEqualTo(StatusVenda.CONFIRMADA);
        assertSaldos(cimento, "10", "2");

        problema.setNome("Comércio Corrigido");
        clienteRepository.saveAndFlush(problema);
        var outra = notas.emitirVenda(vendaId);
        assertThat(outra.id()).isNotEqualTo(nota.id());
        processador.rodarCiclo();
        autorizar(outra.id());
        assertThat(nota(outra.id()).status()).isEqualTo(StatusNotaFiscal.AUTORIZADA);
        assertSaldos(cimento, "8", "0");
    }

    @Test
    void emProcessamentoAVendaFicaTravada() {
        Long vendaId = confirmada(construtora, item(cimento, "1", "40.00"));
        notas.emitirVenda(vendaId);

        assertThatThrownBy(() -> notas.emitirVenda(vendaId)).hasMessageContaining("em processamento");
        assertThatThrownBy(() -> vendas.faturar(vendaId, new FaturamentoRequest(null))).hasMessageContaining("em processamento");
        assertThatThrownBy(() -> vendas.cancelar(vendaId)).hasMessageContaining("em processamento");
    }

    @Test
    void vendaSemClienteNaoTemNfe() {
        var orcamento = vendas.criarOrcamento(new VendaRequest(null, FormaPagamento.DINHEIRO, null, null, null, null,
                List.of(item(cimento, "1", "40.00"))));
        vendas.confirmar(orcamento.id());

        assertThatThrownBy(() -> notas.emitirVenda(orcamento.id())).hasMessageContaining("escolha o cliente");
    }

    // ---------- cancelamento ----------

    @Test
    void cancelarANfeDevolveOEstoqueEVoltaOPedidoParaConfirmado() {
        Long vendaId = confirmada(construtora, item(cimento, "4", "42.90"));
        var nota = autorizada(vendaId);
        assertSaldos(cimento, "6", "0");

        var cancelada = notas.cancelar(nota.id(), "Cliente desistiu da compra no mesmo dia");
        assertThat(cancelada.status()).isEqualTo(StatusNotaFiscal.CANCELADA);
        assertThat(cancelada.eventos()).singleElement().satisfies(e -> {
            assertThat(e.tipo()).isEqualTo(TipoEvento.CANCELAMENTO);
            assertThat(e.texto()).isEqualTo("Cliente desistiu da compra no mesmo dia");
            assertThat(e.temXml()).isTrue();
        });

        var venda = venda(vendaId);
        assertThat(venda.status()).isEqualTo(StatusVenda.CONFIRMADA);
        assertThat(venda.documento()).isNull();
        assertThat(venda.chaveNota()).isNull();
        assertSaldos(cimento, "10", "4");
        assertThat(movimentacaoRepository.findAll().stream()
                .filter(m -> vendaId.equals(m.getVendaId()) && m.getMotivo() == MotivoMovimentacao.ESTORNO_VENDA))
                .hasSize(1);

        // O PIX da venda volta ao cliente pelo caixa
        assertThat(caixaMovimentoRepository.findByVendaIdOrderById(vendaId))
                .extracting(m -> m.getTipo() + " " + m.getValor().toPlainString())
                .containsExactly("VENDA 171.60", "ESTORNO -171.60");

        // Daí o pedido pode ser cancelado de vez, e a reserva sai
        vendas.cancelar(vendaId);
        assertSaldos(cimento, "10", "0");
    }

    @Test
    void cancelarNfeAPrazoDerrubaAsParcelasSeNadaFoiPago() {
        var aPrazo = vendas.criarOrcamento(new VendaRequest(construtora.getId(), FormaPagamento.PRAZO, 30, null, null, null,
                List.of(item(cimento, "2", "50.00")), 2));
        vendas.confirmar(aPrazo.id());
        var nota = autorizada(aPrazo.id());
        var parcelas = titulos.daVenda(aPrazo.id());
        assertThat(parcelas).hasSize(2);
        assertThat(caixaMovimentoRepository.findByVendaIdOrderById(aPrazo.id())).isEmpty();

        titulos.baixar(parcelas.getFirst().id(), new BaixaRequest(null, new BigDecimal("10.00"), null, null, MeioPagamento.PIX, null));
        assertThatThrownBy(() -> notas.cancelar(nota.id(), "Cliente desistiu da compra no mesmo dia"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("parcela recebida");
        assertThat(nota(nota.id()).status()).isEqualTo(StatusNotaFiscal.AUTORIZADA);

        var baixa = titulos.buscar(parcelas.getFirst().id()).baixas().getFirst();
        titulos.estornarBaixa(parcelas.getFirst().id(), baixa.id());
        notas.cancelar(nota.id(), "Cliente desistiu da compra no mesmo dia");
        assertThat(titulos.daVenda(aPrazo.id())).extracting(TituloResponse::status)
                .containsOnly(StatusTitulo.CANCELADO);
    }

    @Test
    void nfeAVistaPedeCaixaAbertoNoPedidoMasAAutorizacaoNaoPara() {
        Long vendaId = confirmada(construtora, item(cimento, "1", "42.90"));
        caixaService.fechar(BigDecimal.ZERO, null);
        assertThatThrownBy(() -> notas.emitirVenda(vendaId))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Abra o caixa");

        caixaService.abrir(BigDecimal.ZERO);
        var nota = notas.emitirVenda(vendaId);
        caixaService.fechar(BigDecimal.ZERO, null);
        processador.rodarCiclo();
        autorizar(nota.id());

        // Autorizada com o caixa fechado: o dinheiro fica registrado fora de caixa, sem perder a venda
        assertThat(caixaMovimentoRepository.findByVendaIdOrderById(vendaId)).singleElement().satisfies(m -> {
            assertThat(m.getCaixaId()).isNull();
            assertThat(m.getValor()).isEqualByComparingTo("42.90");
        });
    }

    @Test
    void cancelamentoForaDoPrazoOuDepoisDeDevolucaoERecusado() {
        Long vendaId = confirmada(construtora, item(cimento, "4", "42.90"));
        var nota = autorizada(vendaId);
        Long itemId = venda(vendaId).itens().get(0).id();
        vendas.devolver(vendaId, new DevolucaoRequest(List.of(new DevolucaoRequest.Item(itemId, BigDecimal.ONE)), null));

        assertThatThrownBy(() -> notas.cancelar(nota.id(), "Cliente desistiu da compra no mesmo dia"))
                .hasMessageContaining("já tem devolução");

        var entidade = notaRepository.findById(nota.id()).orElseThrow();
        entidade.setAutorizadaEm(LocalDateTime.now().minusHours(25));
        notaRepository.saveAndFlush(entidade);
        assertThatThrownBy(() -> notas.cancelar(nota.id(), "Cliente desistiu da compra no mesmo dia"))
                .hasMessageContaining("24 horas");
        assertThat(nota(nota.id()).status()).isEqualTo(StatusNotaFiscal.AUTORIZADA);
    }

    @Test
    void vendaComNfeNaoSeCancelaPeloPedido() {
        Long vendaId = confirmada(construtora, item(cimento, "1", "40.00"));
        autorizada(vendaId);

        assertThatThrownBy(() -> vendas.cancelar(vendaId)).hasMessageContaining("cancele a NF-e");
        assertThatThrownBy(() -> vendas.informarNota(vendaId, new FaturamentoRequest("123"))).hasMessageContaining("já tem a nota");
    }

    // ---------- devolução e carta de correção ----------

    @Test
    void nfeDeDevolucaoReferenciaAVendaEEntraNoEstoqueNaAutorizacao() throws Exception {
        Long vendaId = confirmada(construtora, item(cimento, "4", "42.90"), item(areia, "5", "4.00"));
        var notaVenda = autorizada(vendaId);
        var itens = venda(vendaId).itens();

        var nota = notas.emitirDevolucao(vendaId, new DevolucaoRequest(List.of(
                new DevolucaoRequest.Item(itens.get(0).id(), new BigDecimal("1"))), "Saco rasgado"));
        assertSaldos(cimento, "6", "0");

        DadosNfe dados = json.readValue(notaRepository.findById(nota.id()).orElseThrow().getRequisicao(), DadosNfe.class);
        assertThat(dados.tipoDocumento()).isZero();
        assertThat(dados.finalidade()).isEqualTo(4);
        assertThat(dados.chavesReferenciadas()).containsExactly(notaVenda.chave());
        assertThat(dados.itens()).singleElement().satisfies(i -> {
            assertThat(i.cfop()).isEqualTo("1202");
            assertThat(i.csosn()).isEqualTo("900");
            assertThat(i.valorBruto()).isEqualByComparingTo("42.90");
        });
        assertThat(dados.pagamentos().get(0).forma()).isEqualTo("90");

        processador.rodarCiclo();
        autorizar(nota.id());
        assertThat(nota(nota.id()).status()).isEqualTo(StatusNotaFiscal.AUTORIZADA);
        assertSaldos(cimento, "7", "0");
        assertThat(venda(vendaId).itens().get(0).quantidadeDevolvida()).isEqualByComparingTo("1");
        assertThat(movimentacaoRepository.findAll().stream()
                .filter(m -> vendaId.equals(m.getVendaId()) && m.getMotivo() == MotivoMovimentacao.DEVOLUCAO_CLIENTE))
                .singleElement().satisfies(m -> assertThat(m.getObservacao()).isEqualTo("Saco rasgado"));

        // Não devolve mais do que foi vendido, nem por nota
        assertThatThrownBy(() -> notas.emitirDevolucao(vendaId, new DevolucaoRequest(List.of(
                new DevolucaoRequest.Item(itens.get(0).id(), new BigDecimal("4"))), null)))
                .hasMessageContaining("só falta devolver 3");
    }

    @Test
    void nfeDeDevolucaoSoParaVendaComNfeDoSistema() {
        Long vendaId = confirmada(construtora, item(cimento, "1", "40.00"));
        String base = "52" + "2702" + CNPJ_LOJA + "55" + "001" + "000000077" + "1" + "12345678";
        vendas.faturar(vendaId, new FaturamentoRequest(base + ChaveAcesso.digito(base)));
        Long itemId = venda(vendaId).itens().get(0).id();

        assertThatThrownBy(() -> notas.emitirDevolucao(vendaId, new DevolucaoRequest(
                List.of(new DevolucaoRequest.Item(itemId, BigDecimal.ONE)), null)))
                .hasMessageContaining("não tem NF-e emitida pelo sistema");
    }

    @Test
    void cartaDeCorrecaoFicaRegistradaComOPdf() throws Exception {
        var nota = autorizada(confirmada(construtora, item(cimento, "1", "40.00")));

        var corrigida = notas.cartaCorrecao(nota.id(), "Endereço de entrega: Rua 3, quadra 4, lote 5");
        assertThat(corrigida.eventos()).singleElement().satisfies(e -> {
            assertThat(e.tipo()).isEqualTo(TipoEvento.CARTA_CORRECAO);
            assertThat(e.sequencia()).isPositive();
            assertThat(e.temPdf()).isTrue();
        });
        Long eventoId = corrigida.eventos().get(0).id();

        mvc.perform(get("/api/notas-fiscais/" + nota.id() + "/eventos/" + eventoId + "/pdf"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/notas-fiscais/" + nota.id() + "/carta-correcao")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"correcao\":\"curta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.correcao").value("A correção precisa ter de 15 a 1000 caracteres"));
    }

    // ---------- webhook ----------

    @Test
    void webhookSoAceitaOTokenEAdiantaAConsulta() throws Exception {
        var nota = notas.emitirVenda(confirmada(construtora, item(cimento, "1", "40.00")));
        processador.rodarCiclo();
        var entidade = notaRepository.findById(nota.id()).orElseThrow();
        entidade.setProximaConsulta(LocalDateTime.now().plusHours(1));
        notaRepository.saveAndFlush(entidade);
        String corpo = "{\"ref\":\"" + entidade.getReferencia() + "\",\"status\":\"autorizado\"}";

        // Sem login: a API fiscal não tem usuário no sistema
        mvc.perform(post("/api/fiscal/webhook").with(anonymous()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/fiscal/webhook").with(anonymous()).header("X-Fiscal-Token", "errado")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/fiscal/webhook").with(anonymous()).header("X-Fiscal-Token", "token-do-webhook-de-teste")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isNoContent());

        // O aviso não autoriza nada sozinho: só a consulta seguinte
        assertThat(nota(nota.id()).status()).isEqualTo(StatusNotaFiscal.PROCESSANDO);
        processador.rodarCiclo();
        assertThat(nota(nota.id()).status()).isEqualTo(StatusNotaFiscal.AUTORIZADA);
    }

    @Test
    void configuracaoInformaOAmbiente() throws Exception {
        mvc.perform(get("/api/notas-fiscais/configuracao"))
                .andExpect(jsonPath("$.ativo").value(true))
                .andExpect(jsonPath("$.ambiente").value("SIMULACAO"));
    }

    // ---------- apoio ----------

    private NotaFiscalResponse autorizada(Long vendaId) {
        var nota = notas.emitirVenda(vendaId);
        processador.rodarCiclo();
        autorizar(nota.id());
        var autorizada = nota(nota.id());
        assertThat(autorizada.status()).isEqualTo(StatusNotaFiscal.AUTORIZADA);
        return autorizada;
    }

    /** Adianta a consulta, como o webhook faria, e roda o worker. */
    private void autorizar(Long notaId) {
        processador.antecipar(notaRepository.findById(notaId).orElseThrow().getReferencia());
        processador.rodarCiclo();
    }

    private NotaFiscalResponse nota(Long id) {
        return notas.buscar(id);
    }

    private com.almoxarifado.venda.dto.VendaResponse venda(Long id) {
        return vendas.buscar(id);
    }

    private Long confirmada(Cliente cliente, VendaRequest.Item... itens) {
        var venda = vendas.criarOrcamento(new VendaRequest(cliente.getId(), FormaPagamento.PIX, null, null, null, null, List.of(itens)));
        vendas.confirmar(venda.id());
        return venda.id();
    }

    private static VendaRequest.Item item(Produto produto, String quantidade, String preco) {
        return new VendaRequest.Item(produto.getId(), new BigDecimal(quantidade), new BigDecimal(preco));
    }

    private Produto produto(String codigo, String ncm, String saldo) {
        return produtoRepository.saveAndFlush(Produto.builder()
                .codigo(codigo).nome(codigo).ncm(ncm).unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal(saldo)).precoCusto(new BigDecimal("30.00"))
                .build());
    }

    private Cliente cliente(String nome, String documento, String email) {
        var c = new Cliente();
        c.setNome(nome);
        c.setCpfCnpj(documento);
        c.setEmail(email);
        c.setIndicadorIe(IndicadorIe.NAO_CONTRIBUINTE);
        c.setEndereco(endereco("Avenida 2", "GO", "5208707"));
        return clienteRepository.saveAndFlush(c);
    }

    private static Endereco endereco(String logradouro, String uf, String codigoMunicipio) {
        return new Endereco("74000000", logradouro, "100", null, "Centro", "Cidade", codigoMunicipio, uf);
    }

    private void assertSaldos(Produto produto, String fisico, String reservado) {
        var p = produtoRepository.findById(produto.getId()).orElseThrow();
        assertThat(p.getEstoqueAtual()).as("físico de " + p.getCodigo()).isEqualByComparingTo(fisico);
        assertThat(p.getEstoqueReservado()).as("reservado de " + p.getCodigo()).isEqualByComparingTo(reservado);
    }
}
