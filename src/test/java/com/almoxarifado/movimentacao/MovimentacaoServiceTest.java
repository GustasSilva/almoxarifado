package com.almoxarifado.movimentacao;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.dto.MovimentacaoResponse;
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
import org.springframework.security.test.context.support.WithMockUser;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegracaoTest
@WithMockUser("estoque@teste.com")
class MovimentacaoServiceTest {

    @Autowired MovimentacaoService service;
    @Autowired MovimentacaoRepository movimentacaoRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired UsuarioRepository usuarioRepository;

    private Produto produto;

    @BeforeEach
    void preparar() {
        usuarioRepository.save(Usuario.builder().nome("Estoque").email("estoque@teste.com").senha("x").build());
        produto = produtoRepository.save(Produto.builder()
                .codigo("TESTE-1").nome("Parafuso").unidadeMedida(UnidadeMedida.UN).build());
    }

    @Test
    void entradaSomaESaidaSubtraiDoSaldo() {
        var entrada = registrar(TipoMovimentacao.ENTRADA, "100");
        var saida = registrar(TipoMovimentacao.SAIDA, "30.5");

        assertThat(entrada.estoqueAntes()).isEqualByComparingTo("0");
        assertThat(entrada.estoqueDepois()).isEqualByComparingTo("100");
        assertThat(saida.estoqueAntes()).isEqualByComparingTo("100");
        assertThat(saida.estoqueDepois()).isEqualByComparingTo("69.5");
        assertThat(saldo()).isEqualByComparingTo("69.5");
    }

    @Test
    void saidaPodeZerarOSaldo() {
        registrar(TipoMovimentacao.ENTRADA, "10");
        registrar(TipoMovimentacao.SAIDA, "10");

        assertThat(saldo()).isEqualByComparingTo("0");
    }

    @Test
    void saidaMaiorQueOSaldoERecusadaSemMexerNoEstoque() {
        registrar(TipoMovimentacao.ENTRADA, "10");
        long antes = movimentacaoRepository.count();

        assertThatThrownBy(() -> registrar(TipoMovimentacao.SAIDA, "10.001"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Estoque insuficiente");

        assertThat(saldo()).isEqualByComparingTo("10");
        assertThat(movimentacaoRepository.count()).isEqualTo(antes);
    }

    private MovimentacaoResponse registrar(TipoMovimentacao tipo, String quantidade) {
        return service.registrar(new MovimentacaoRequest(
                tipo, MotivoMovimentacao.OUTRO, produto.getId(), new BigDecimal(quantidade),
                new BigDecimal("1.00"), null, null, null));
    }

    private BigDecimal saldo() {
        return produtoRepository.findById(produto.getId()).orElseThrow().getEstoqueAtual();
    }
}
