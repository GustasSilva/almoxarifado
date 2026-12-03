package com.almoxarifado.fiscal;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.fiscal.entity.Destino;
import com.almoxarifado.fiscal.entity.ModeloDocumento;
import com.almoxarifado.fiscal.entity.OperacaoFiscal;
import com.almoxarifado.fiscal.entity.RegraFiscal;
import com.almoxarifado.fiscal.repository.RegraFiscalRepository;
import com.almoxarifado.fiscal.service.RegraFiscalService;
import com.almoxarifado.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Set;

import static com.almoxarifado.empresa.entity.RegimeTributario.MEI;
import static com.almoxarifado.empresa.entity.RegimeTributario.SIMPLES_NACIONAL;
import static com.almoxarifado.fiscal.entity.ModeloDocumento.NFCE;
import static com.almoxarifado.fiscal.entity.ModeloDocumento.NFE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegracaoTest
class RegraFiscalTest {

    @Autowired RegraFiscalService service;
    @Autowired RegraFiscalRepository repository;

    @ParameterizedTest
    @CsvSource({
            "VENDA,            INTERNA,       NFE,  102, 5102",
            "VENDA,            INTERESTADUAL, NFE,  102, 6102",
            "VENDA,            INTERNA,       NFCE, 102, 5102",
            "DEVOLUCAO_VENDA,  INTERNA,       NFE,  900, 1202",
            "DEVOLUCAO_VENDA,  INTERESTADUAL, NFE,  900, 2202",
            "DEVOLUCAO_COMPRA, INTERNA,       NFE,  900, 5202",
            "DEVOLUCAO_COMPRA, INTERESTADUAL, NFE,  900, 6202",
            "REMESSA,          INTERNA,       NFE,  900, 5904",
            "RETORNO_REMESSA,  INTERESTADUAL, NFE,  900, 2904",
    })
    void meiUsaCsosnECfopDaNota(OperacaoFiscal operacao, Destino destino, ModeloDocumento modelo,
                                String csosn, String cfop) {
        for (boolean st : new boolean[]{false, true}) {
            var regra = service.resolver(MEI, operacao, destino, modelo, st);
            assertThat(regra.getCsosn()).isEqualTo(csosn);
            assertThat(regra.getCfop()).isEqualTo(cfop);
        }
    }

    @Test
    void nfceSoServeParaVendaDentroDoEstado() {
        assertThatThrownBy(() -> service.resolver(MEI, OperacaoFiscal.VENDA, Destino.INTERESTADUAL, NFCE, false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Sem regra fiscal");
        assertThatThrownBy(() -> service.resolver(MEI, OperacaoFiscal.DEVOLUCAO_VENDA, Destino.INTERNA, NFCE, false))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void regimeSemRegrasCadastradasNaoEmite() {
        assertThatThrownBy(() -> service.resolver(SIMPLES_NACIONAL, OperacaoFiscal.VENDA, Destino.INTERNA, NFE, false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SIMPLES_NACIONAL");
    }

    /** Listas das regras N12a-80, N12a-81, N12a-90 e N12a-91 da NT 2024.001 v1.20. */
    @Test
    void toda_regra_do_mei_passa_na_validacao_da_sefaz() {
        var cfopCom900 = Set.of("1202", "1904", "2202", "2904", "5202", "5904", "6202", "6904",
                "1501", "1503", "1504", "1505", "1506", "1553", "2501", "2503", "2504", "2505", "2506", "2553",
                "5501", "5502", "5504", "5505", "5551", "5933", "6501", "6502", "6504", "6505", "6551", "6933");
        List<RegraFiscal> regras = repository.findByRegimeOrderByOperacaoAscModeloAscDestinoAsc(MEI);

        assertThat(regras).hasSize(11);
        for (var r : regras) {
            var descricao = r.getOperacao() + " " + r.getDestino() + " " + r.getModelo();
            if (r.getModelo() == NFCE) {
                assertThat(r.getCsosn()).as(descricao).isIn("102", "300");
                assertThat(r.getCfop()).as(descricao).isEqualTo("5102");
            } else {
                assertThat(r.getCsosn()).as(descricao).isIn("102", "300", "400", "900");
                if (r.getCsosn().equals("102")) assertThat(r.getCfop()).as(descricao).isIn("5102", "6102");
                if (r.getCsosn().equals("900")) assertThat(r.getCfop()).as(descricao).isIn(cfopCom900);
            }
            // CFOP 5/6 = saída; 1/2 = entrada. 1 e 5 dentro do estado, 2 e 6 fora.
            var primeiro = r.getCfop().charAt(0);
            assertThat(r.getDestino() == Destino.INTERNA ? "15" : "26").as(descricao).contains(String.valueOf(primeiro));
            assertThat(r.getFonte()).as(descricao).startsWith("NT 2024.001 v1.20");
        }
    }
}
