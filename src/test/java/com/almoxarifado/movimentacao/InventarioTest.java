package com.almoxarifado.movimentacao;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.movimentacao.dto.InventarioRequest;
import com.almoxarifado.movimentacao.dto.InventarioRequest.Contagem;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.service.MovimentacaoService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.entity.UnidadeMedida;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
@WithMockUser(username = "estoque@teste.com", roles = "OPERADOR")
class InventarioTest {

    @Autowired MockMvc mvc;
    @Autowired MovimentacaoService service;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired UsuarioRepository usuarioRepository;

    private Produto parafuso;
    private Produto arruela;
    private Produto bucha;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        parafuso = novo("INV-1", "10", "0.20");
        arruela = novo("INV-2", "4", "0.05");
        bucha = novo("INV-3", "8", null);
    }

    @Test
    void lancaSoADiferencaEntreContagemESaldo() {
        var resultado = service.inventario(new InventarioRequest(List.of(
                new Contagem(parafuso.getId(), new BigDecimal("7")),
                new Contagem(arruela.getId(), new BigDecimal("15.5")),
                new Contagem(bucha.getId(), new BigDecimal("8"))), null));

        assertThat(resultado.ajustados()).isEqualTo(2);
        assertThat(resultado.semDiferenca()).isEqualTo(1);
        assertThat(saldo(parafuso)).isEqualByComparingTo("7");
        assertThat(saldo(arruela)).isEqualByComparingTo("15.5");
        assertThat(saldo(bucha)).isEqualByComparingTo("8");

        var saida = resultado.movimentacoes().get(0);
        assertThat(saida.tipo()).isEqualTo(TipoMovimentacao.SAIDA);
        assertThat(saida.motivo()).isEqualTo(MotivoMovimentacao.AJUSTE_INVENTARIO);
        assertThat(saida.quantidade()).isEqualByComparingTo("3");
        assertThat(saida.valorTotal()).isEqualByComparingTo("0.60");
        assertThat(resultado.movimentacoes().get(1).tipo()).isEqualTo(TipoMovimentacao.ENTRADA);
    }

    @Test
    void ajusteNaoMudaOCustoMedio() {
        service.inventario(new InventarioRequest(List.of(new Contagem(parafuso.getId(), new BigDecimal("50"))), null));

        assertThat(produtoRepository.findById(parafuso.getId()).orElseThrow().getPrecoCusto()).isEqualByComparingTo("0.20");
    }

    @Test
    void compraManualComPrecoZeroNaoMexeNoCusto() {
        service.registrar(new MovimentacaoRequest(TipoMovimentacao.ENTRADA, MotivoMovimentacao.COMPRA,
                parafuso.getId(), new BigDecimal("10"), BigDecimal.ZERO, null, null, null));

        assertThat(produtoRepository.findById(parafuso.getId()).orElseThrow().getPrecoCusto()).isEqualByComparingTo("0.20");
    }

    @Test
    void produtoRepetidoNaContagemERecusado() {
        assertThatThrownBy(() -> service.inventario(new InventarioRequest(List.of(
                new Contagem(parafuso.getId(), new BigDecimal("1")),
                new Contagem(parafuso.getId(), new BigDecimal("2"))), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("repetido");
        assertThat(saldo(parafuso)).isEqualByComparingTo("10");
    }

    @Test
    void contagemNegativaVolta400() throws Exception {
        mvc.perform(post("/api/movimentacoes/inventario")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contagens\":[{\"produtoId\":%d,\"quantidadeContada\":-1}]}".formatted(parafuso.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos['contagens[0].quantidadeContada']").value("A contagem não pode ser negativa"));
    }

    private Produto novo(String codigo, String saldo, String custo) {
        return produtoRepository.saveAndFlush(Produto.builder()
                .codigo(codigo).nome(codigo).unidadeMedida(UnidadeMedida.UN)
                .estoqueAtual(new BigDecimal(saldo))
                .precoCusto(custo == null ? null : new BigDecimal(custo))
                .build());
    }

    private BigDecimal saldo(Produto p) {
        return produtoRepository.findById(p.getId()).orElseThrow().getEstoqueAtual();
    }
}
