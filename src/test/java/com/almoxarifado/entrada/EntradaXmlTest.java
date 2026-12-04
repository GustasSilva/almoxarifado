package com.almoxarifado.entrada;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.entrada.dto.LancamentoRequest;
import com.almoxarifado.financeiro.entity.TipoTitulo;
import com.almoxarifado.financeiro.repository.TituloRepository;
import com.almoxarifado.entrada.dto.NotaEntradaResponse;
import com.almoxarifado.entrada.entity.StatusNotaEntrada;
import com.almoxarifado.entrada.repository.NotaEntradaRepository;
import com.almoxarifado.entrada.service.NotaEntradaService;
import com.almoxarifado.fornecedor.repository.FornecedorRepository;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.repository.MovimentacaoRepository;
import com.almoxarifado.movimentacao.service.MovimentacaoService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class EntradaXmlTest {

    @Autowired MockMvc mvc;
    @Autowired NotaEntradaService service;
    @Autowired NotaEntradaRepository notaRepository;
    @Autowired MovimentacaoService movimentacaoService;
    @Autowired MovimentacaoRepository movimentacaoRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired FornecedorRepository fornecedorRepository;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired TituloRepository tituloRepository;

    private Produto parafuso;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        var empresa = new Empresa();
        empresa.setRazaoSocial("Loja Teste");
        empresa.setCnpj(NfeDeTeste.CNPJ_LOJA);
        empresa.setRegime(RegimeTributario.MEI);
        empresa.setDataInicioAtividade(LocalDate.of(2027, 2, 1));
        empresaRepository.saveAndFlush(empresa);
        parafuso = produtoRepository.saveAndFlush(Produto.builder()
                .codigo("PAR-6X40").nome("Parafuso 6x40").unidadeMedida(UnidadeMedida.UN).build());
    }

    // ---------- importação ----------

    @Test
    void importaSemMexerNoEstoqueECadastraOFornecedor() {
        long movimentacoes = movimentacaoRepository.count();

        var nota = service.importar(new NfeDeTeste()
                .item("P640", "PARAFUSO SEXT 6X40 CX100", "7890000000017", "CX", "2.0000", "15.50", "3.00", "1.00", "2.00", "4.00")
                .bytes());

        assertThat(nota.status()).isEqualTo(StatusNotaEntrada.PENDENTE);
        assertThat(nota.numero()).isEqualTo(123);
        assertThat(nota.dataEmissao()).isEqualTo(LocalDate.of(2027, 3, 10));
        assertThat(nota.valorTotal()).isEqualByComparingTo("39.00");
        var item = nota.itens().getFirst();
        assertThat(item.codigoFornecedor()).isEqualTo("P640");
        assertThat(item.unidade()).isEqualTo("CX");
        assertThat(item.ncm()).isEqualTo("73181500");
        assertThat(item.cest()).isEqualTo("1001500");
        assertThat(item.gtin()).isEqualTo("7890000000017");
        // 31,00 de produtos + 3 de frete - 1 de desconto + 2 de IPI + 4 de ST
        assertThat(item.custoTotal()).isEqualByComparingTo("39.00");
        assertThat(item.produto()).isNull();

        var fornecedor = fornecedorRepository.findByCnpj(NfeDeTeste.CNPJ_FORNECEDOR).orElseThrow();
        assertThat(fornecedor.getRazaoSocial()).isEqualTo("Distribuidora Exemplo Ltda");
        assertThat(fornecedor.getEndereco().getCodigoMunicipio()).isEqualTo("5208707");
        assertThat(movimentacaoRepository.count()).isEqualTo(movimentacoes);
        assertThat(notaRepository.buscarXml(nota.id()).orElseThrow()).startsWith("<?xml").contains("<nfeProc");
    }

    @Test
    void mesmaNotaNaoEntraDuasVezes() {
        service.importar(nfeComUmItem().bytes());

        assertThatThrownBy(() -> service.importar(nfeComUmItem().bytes()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já foi importada");
    }

    @Test
    void recusaOQueNaoServeDeEntrada() {
        recusa(n -> n.destinatario = "11444777000161", "não é para a loja");
        recusa(n -> n.semProtocolo = true, "protocolo de autorização");
        recusa(n -> n.cStat = "302", "não está autorizada");
        recusa(n -> n.tpAmb = "2", "homologação");
        recusa(n -> n.mod = "65", "modelo 55");
        recusa(n -> n.tpNF = "0", "nota de entrada do próprio fornecedor");
        recusa(n -> n.finNFe = "4", "Só nota normal");
        recusa(n -> n.digitoErrado = true, "chave de acesso");
        assertThat(notaRepository.count()).isZero();
    }

    @Test
    void recusaXmlComEntidadeExterna() {
        var nota = nfeComUmItem();
        nota.antesDaRaiz = "<!DOCTYPE nfeProc [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>";

        assertThatThrownBy(() -> service.importar(nota.bytes()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Não foi possível ler o arquivo");
    }

    @Test
    void recusaArquivoQueNaoEXml() {
        assertThatThrownBy(() -> service.importar("isto não é xml".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Não foi possível ler o arquivo");
        assertThatThrownBy(() -> service.importar(new byte[0]))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Envie o arquivo");
    }

    // ---------- lançamento ----------

    @Test
    void lancaConvertendoCaixaEmUnidadeComCustoDaNota() {
        var nota = service.importar(new NfeDeTeste()
                .item("P640", "PARAFUSO SEXT 6X40 CX100", null, "CX", "2.0000", "15.50", "3.00", "1.00", "2.00", "4.00")
                .bytes());

        var lancada = lancar(nota, parafuso, "100");

        assertThat(lancada.status()).isEqualTo(StatusNotaEntrada.LANCADA);
        assertThat(lancada.lancadaPor()).isEqualTo("Estoque");
        var produto = produtoRepository.findById(parafuso.getId()).orElseThrow();
        assertThat(produto.getEstoqueAtual()).isEqualByComparingTo("200");
        // 39,00 / 200 unidades
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("0.1950");
        assertThat(produto.getNcm()).isEqualTo("73181500");
        assertThat(produto.getCest()).isEqualTo("1001500");

        var mov = movimentacaoRepository.findTop10ByOrderByCriadoEmDesc().getFirst();
        assertThat(mov.getTipo()).isEqualTo(TipoMovimentacao.ENTRADA);
        assertThat(mov.getMotivo()).isEqualTo(MotivoMovimentacao.COMPRA);
        assertThat(mov.getQuantidade()).isEqualByComparingTo("200");
        assertThat(mov.getNotaEntradaId()).isEqualTo(nota.id());
        assertThat(mov.getNumeroDocumento()).isEqualTo("NF-e 123");
        assertThat(mov.getFornecedor().getCnpj()).isEqualTo(NfeDeTeste.CNPJ_FORNECEDOR);
    }

    @Test
    void lancarGeraUmaContaAPagarPorDuplicata() {
        var nota = service.importar(new NfeDeTeste()
                .item("P640", "PARAFUSO 6X40", null, "UN", "10", "30.00")
                .duplicata("001", "2027-04-09", "150.00")
                .duplicata("002", "2027-05-09", "150.00")
                .bytes());
        lancar(nota, parafuso, "1");

        var contas = tituloRepository.findByNotaEntradaIdOrderByParcela(nota.id());
        assertThat(contas).hasSize(2);
        assertThat(contas.get(0).getTipo()).isEqualTo(TipoTitulo.PAGAR);
        assertThat(contas.get(0).getDocumento()).isEqualTo("001");
        assertThat(contas.get(0).getVencimento()).isEqualTo(LocalDate.of(2027, 4, 9));
        assertThat(contas.get(1).getValor()).isEqualByComparingTo("150.00");
        assertThat(contas.get(1).getTotalParcelas()).isEqualTo(2);
        assertThat(contas.get(0).getFornecedor().getCnpj()).isEqualTo(NfeDeTeste.CNPJ_FORNECEDOR);
        assertThat(contas.get(0).getDescricao()).isEqualTo("NF-e 123 de Distribuidora Exemplo Ltda");
    }

    @Test
    void notaSemDuplicataViraUmaContaVencendoNaEmissao() {
        var nota = service.importar(nfeComUmItem().bytes());
        lancar(nota, parafuso, "1");

        var contas = tituloRepository.findByNotaEntradaIdOrderByParcela(nota.id());
        assertThat(contas).singleElement().satisfies(c -> {
            assertThat(c.getValor()).isEqualByComparingTo("3.00");
            assertThat(c.getVencimento()).isEqualTo(LocalDate.of(2027, 3, 10));
        });
    }

    @Test
    void custoMedioPonderaOSaldoAnterior() {
        movimentacaoService.registrar(new MovimentacaoRequest(TipoMovimentacao.ENTRADA, MotivoMovimentacao.COMPRA,
                parafuso.getId(), new BigDecimal("100"), new BigDecimal("0.10"), null, null, null));
        var nota = service.importar(new NfeDeTeste()
                .item("P640", "PARAFUSO 6X40", null, "UN", "300", "0.30").bytes());

        lancar(nota, parafuso, "1");

        var produto = produtoRepository.findById(parafuso.getId()).orElseThrow();
        assertThat(produto.getEstoqueAtual()).isEqualByComparingTo("400");
        // (100 x 0,10 + 300 x 0,30) / 400
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("0.2500");
    }

    @Test
    void custoMedioSemSaldoUsaOCustoDaCompra() {
        assertThat(MovimentacaoService.custoMedio(new BigDecimal("-5"), new BigDecimal("9"),
                new BigDecimal("10"), new BigDecimal("2"))).isEqualByComparingTo("2");
        assertThat(MovimentacaoService.custoMedio(BigDecimal.ZERO, null,
                new BigDecimal("10"), new BigDecimal("2"))).isEqualByComparingTo("2");
    }

    @Test
    void proximaNotaDoFornecedorJaVemLigadaAoProduto() {
        var primeira = service.importar(new NfeDeTeste()
                .item("P640", "PARAFUSO SEXT 6X40 CX100", null, "CX", "1", "15.50").bytes());
        lancar(primeira, parafuso, "100");

        var segunda = new NfeDeTeste();
        segunda.numero = 124;
        var nota = service.importar(segunda
                .item("P640", "PARAFUSO SEXT 6X40 CX100", null, "CX", "3", "15.50")
                .item("P999", "ARRUELA LISA 1/4", null, "UN", "50", "0.05").bytes());

        assertThat(nota.itens().get(0).produto().id()).isEqualTo(parafuso.getId());
        assertThat(nota.itens().get(0).fator()).isEqualByComparingTo("100");
        assertThat(nota.itens().get(1).produto()).isNull();
    }

    @Test
    void produtoComOMesmoCodigoDeBarrasEhSugerido() {
        parafuso.setGtin("7890000000017");
        produtoRepository.saveAndFlush(parafuso);

        var nota = service.importar(new NfeDeTeste()
                .item("P640", "PARAFUSO 6X40", "7890000000017", "UN", "10", "0.30").bytes());

        assertThat(nota.itens().getFirst().produto().id()).isEqualTo(parafuso.getId());
        assertThat(nota.itens().getFirst().fator()).isEqualByComparingTo("1");
    }

    @Test
    void naoLancaComItemSemProdutoNemDuasVezes() {
        var nota = service.importar(new NfeDeTeste()
                .item("P640", "PARAFUSO", null, "UN", "10", "0.30")
                .item("P999", "ARRUELA", null, "UN", "10", "0.05").bytes());
        var primeiroItem = nota.itens().getFirst().id();

        assertThatThrownBy(() -> service.lancar(nota.id(), new LancamentoRequest(List.of(
                new LancamentoRequest.Item(primeiroItem, parafuso.getId(), BigDecimal.ONE)))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Falta: item 2");
        assertThat(produtoRepository.findById(parafuso.getId()).orElseThrow().getEstoqueAtual()).isEqualByComparingTo("0");

        lancar(nota, parafuso, "1");
        assertThatThrownBy(() -> lancar(nota, parafuso, "1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já foi lançada");
        assertThat(produtoRepository.findById(parafuso.getId()).orElseThrow().getEstoqueAtual()).isEqualByComparingTo("20");
    }

    @Test
    void soExcluiNotaAindaNaoLancada() {
        var pendente = service.importar(nfeComUmItem().bytes());
        service.excluir(pendente.id());
        assertThat(notaRepository.findById(pendente.id())).isEmpty();

        var nota = service.importar(nfeComUmItem().bytes());
        lancar(nota, parafuso, "1");
        assertThatThrownBy(() -> service.excluir(nota.id()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("não pode ser excluída");
    }

    @Test
    void comprasDoAnoSomamAsNotasPelaDataDeEmissao() {
        var janeiro = nfeComUmItem();
        janeiro.emissao = "2027-01-05T08:00:00-03:00";
        service.importar(janeiro.bytes());
        var marco = nfeComUmItem();
        marco.numero = 200;
        service.importar(marco.bytes());
        var dezembroAnterior = nfeComUmItem();
        dezembroAnterior.numero = 300;
        dezembroAnterior.emissao = "2026-12-30T08:00:00-03:00";
        service.importar(dezembroAnterior.bytes());

        var compras = service.comprasDoAno(2027);
        assertThat(compras.quantidadeNotas()).isEqualTo(2);
        assertThat(compras.valorTotal()).isEqualByComparingTo("6.00");
    }

    // ---------- HTTP ----------

    @Test
    void uploadListagemEDownloadDoXml() throws Exception {
        var xml = nfeComUmItem().bytes();
        var arquivo = new MockMultipartFile("arquivo", "nota.xml", "text/xml", xml);

        String json = mvc.perform(multipart("/api/notas-entrada").file(arquivo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.itens[0].codigoFornecedor").value("P640"))
                .andReturn().getResponse().getContentAsString();
        String id = json.replaceFirst("\\{\"id\":(\\d+).*", "$1");

        mvc.perform(get("/api/notas-entrada"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(Long.parseLong(id)))
                .andExpect(jsonPath("$.content[0].quantidadeItens").value(1))
                .andExpect(jsonPath("$.content[0].fornecedorNome").value("Distribuidora Exemplo Ltda"));

        byte[] baixado = mvc.perform(get("/api/notas-entrada/" + id + "/xml"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("-nfe.xml")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(baixado, StandardCharsets.UTF_8)).isEqualTo(new String(xml, StandardCharsets.UTF_8));

        mvc.perform(get("/api/notas-entrada/compras-do-ano").param("ano", "2027"))
                .andExpect(jsonPath("$.quantidadeNotas").value(1))
                .andExpect(jsonPath("$.valorTotal").value(3.0));
    }

    @Test
    @WithMockUser(username = "estoque@teste.com", roles = "VISUALIZADOR")
    void visualizadorNaoImporta() throws Exception {
        var arquivo = new MockMultipartFile("arquivo", "nota.xml", "text/xml", nfeComUmItem().bytes());
        mvc.perform(multipart("/api/notas-entrada").file(arquivo)).andExpect(status().isForbidden());
    }

    // ---------- apoio ----------

    private NfeDeTeste nfeComUmItem() {
        return new NfeDeTeste().item("P640", "PARAFUSO 6X40", null, "UN", "10", "0.30");
    }

    private void recusa(Consumer<NfeDeTeste> ajuste, String mensagem) {
        var nota = nfeComUmItem();
        ajuste.accept(nota);
        assertThatThrownBy(() -> service.importar(nota.bytes()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(mensagem);
    }

    private NotaEntradaResponse lancar(NotaEntradaResponse nota, Produto produto, String fator) {
        return service.lancar(nota.id(), new LancamentoRequest(nota.itens().stream()
                .map(i -> new LancamentoRequest.Item(i.id(), produto.getId(), new BigDecimal(fator)))
                .toList()));
    }
}
