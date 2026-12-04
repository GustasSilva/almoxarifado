package com.almoxarifado.financeiro.dto;

import com.almoxarifado.financeiro.entity.*;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Caixa com o resumo: total por meio de pagamento e o dinheiro que devia estar na gaveta
 * (troco inicial mais o que entrou e saiu em dinheiro).
 */
public record CaixaResponse(
        Long id,
        StatusCaixa status,
        BigDecimal valorInicial,
        String abertoPor,
        LocalDateTime abertoEm,
        Map<MeioPagamento, BigDecimal> totalPorMeio,
        BigDecimal dinheiroEsperado,
        BigDecimal valorContado,
        BigDecimal diferenca,
        String observacao,
        String fechadoPor,
        LocalDateTime fechadoEm,
        List<Movimento> movimentos
) {
    public record Movimento(Long id, TipoMovimentoCaixa tipo, MeioPagamento meio, BigDecimal valor, String descricao,
                            Long vendaId, Long tituloId, String usuario, LocalDateTime criadoEm) {
        static Movimento from(CaixaMovimento m) {
            return new Movimento(m.getId(), m.getTipo(), m.getMeio(), m.getValor(), m.getDescricao(), m.getVendaId(),
                    m.getTituloId(), m.getUsuario().getNome(), m.getCriadoEm());
        }
    }

    public static CaixaResponse from(Caixa c, List<CaixaMovimento> movimentos, Map<MeioPagamento, BigDecimal> porMeio) {
        BigDecimal esperado = c.getStatus() == StatusCaixa.FECHADO
                ? c.getValorEsperado()
                : c.getValorInicial().add(porMeio.getOrDefault(MeioPagamento.DINHEIRO, BigDecimal.ZERO));
        BigDecimal diferenca = c.getValorContado() == null ? null : c.getValorContado().subtract(c.getValorEsperado());
        return new CaixaResponse(c.getId(), c.getStatus(), c.getValorInicial(), c.getAbertoPor().getNome(), c.getAbertoEm(),
                porMeio, esperado, c.getValorContado(), diferenca, c.getObservacao(),
                c.getFechadoPor() == null ? null : c.getFechadoPor().getNome(), c.getFechadoEm(),
                movimentos.stream().map(Movimento::from).toList());
    }

    public static String formatar(LocalDateTime quando) {
        return quando.format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm"));
    }

    public static String moeda(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(valor).replace(' ', ' ');
    }
}
