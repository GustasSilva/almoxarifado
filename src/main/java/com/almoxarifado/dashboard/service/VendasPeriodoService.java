package com.almoxarifado.dashboard.service;

import com.almoxarifado.dashboard.dto.VendasPeriodoResponse;
import com.almoxarifado.dashboard.dto.VendasPeriodoResponse.Periodo;
import com.almoxarifado.gestao.service.GestaoService;
import com.almoxarifado.venda.entity.FormaPagamento;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class VendasPeriodoService {

    private static final int MAIS_VENDIDOS = 5;

    /** A venda conta no faturamento; a devolução, no dia em que voltou, pelo valor já com o desconto da venda. */
    private static final String LANCAMENTOS = """
            WITH lancamentos AS (
                SELECT v.faturado_em AS quando, v.forma_pagamento AS forma, v.total AS valor, 1 AS venda
                FROM vendas v
                WHERE v.status IN ('FATURADA', 'ENTREGUE') AND v.faturado_em >= :inicio AND v.faturado_em < :fim
                UNION ALL
                SELECT m.criado_em, v.forma_pagamento,
                       -COALESCE(ROUND(m.quantidade * m.preco_unitario * v.total / NULLIF(v.subtotal, 0), 2), 0), 0
                FROM movimentacoes m JOIN vendas v ON v.id = m.venda_id
                WHERE m.motivo = 'DEVOLUCAO_CLIENTE' AND m.criado_em >= :inicio AND m.criado_em < :fim
            )
            """;

    private final EntityManager em;
    private final GestaoService gestao;

    @Transactional(readOnly = true)
    public VendasPeriodoResponse vendas(Periodo periodo) {
        LocalDateTime agora = LocalDateTime.now();
        LocalDate hoje = agora.toLocalDate();
        boolean porMes = periodo == Periodo.MESES_12;
        int dias = periodo == Periodo.DIAS_7 ? 7 : 30;
        LocalDate inicio = porMes ? hoje.withDayOfMonth(1).minusMonths(11) : hoje.minusDays(dias - 1);

        Map<LocalDate, Soma> serie = new TreeMap<>();
        for (LocalDate d = inicio; !d.isAfter(hoje); d = porMes ? d.plusMonths(1) : d.plusDays(1)) {
            serie.put(d, new Soma());
        }
        Map<FormaPagamento, Soma> formas = new EnumMap<>(FormaPagamento.class);
        for (FormaPagamento forma : FormaPagamento.values()) formas.put(forma, new Soma());
        Soma total = new Soma();
        Soma doDia = new Soma();

        for (Tuple t : porDiaEForma(inicio, hoje)) {
            LocalDate dia = LocalDate.parse(t.get("dia", String.class));
            BigDecimal valor = t.get("valor", BigDecimal.class);
            long vendas = t.get("vendas", Number.class).longValue();
            serie.get(porMes ? dia.withDayOfMonth(1) : dia).somar(valor, vendas);
            formas.get(FormaPagamento.valueOf(t.get("forma", String.class))).somar(valor, vendas);
            total.somar(valor, vendas);
            if (dia.equals(hoje)) doDia.somar(valor, vendas);
        }

        var analise = gestao.analise(inicio, hoje);
        LocalDate inicioAnterior = porMes ? inicio.minusMonths(12) : inicio.minusDays(dias);
        boolean jaVendia = analise.primeiraVenda() != null && !analise.primeiraVenda().isAfter(inicioAnterior);
        BigDecimal anterior = jaVendia
                ? receita(inicioAnterior.atStartOfDay(), porMes ? agora.minusMonths(12) : agora.minusDays(dias)) : null;

        List<VendasPeriodoResponse.Ponto> pontos = new ArrayList<>();
        serie.forEach((dia, s) -> pontos.add(new VendasPeriodoResponse.Ponto(dia, s.valor, s.vendas)));
        List<VendasPeriodoResponse.Forma> porForma = new ArrayList<>();
        formas.forEach((forma, s) -> porForma.add(new VendasPeriodoResponse.Forma(forma, s.valor)));

        return new VendasPeriodoResponse(periodo, inicio, hoje, total.valor, total.vendas,
                total.vendas == 0 ? null : total.valor.divide(BigDecimal.valueOf(total.vendas), 2, RoundingMode.HALF_UP),
                anterior, doDia.valor, doDia.vendas, pontos, porForma,
                analise.produtos().stream().filter(p -> p.receita().signum() > 0).limit(MAIS_VENDIDOS)
                        .map(p -> new VendasPeriodoResponse.MaisVendido(
                                p.produtoId(), p.nome(), p.unidade(), p.quantidade(), p.receita()))
                        .toList());
    }

    @SuppressWarnings("unchecked")
    private List<Tuple> porDiaEForma(LocalDate inicio, LocalDate fim) {
        return em.createNativeQuery(LANCAMENTOS + """
                SELECT TO_CHAR(quando, 'YYYY-MM-DD') AS dia, forma, SUM(valor) AS valor, SUM(venda) AS vendas
                FROM lancamentos GROUP BY 1, 2
                """, Tuple.class)
                .setParameter("inicio", inicio.atStartOfDay())
                .setParameter("fim", fim.plusDays(1).atStartOfDay())
                .getResultList();
    }

    private BigDecimal receita(LocalDateTime inicio, LocalDateTime fim) {
        return (BigDecimal) em.createNativeQuery(LANCAMENTOS + "SELECT COALESCE(SUM(valor), 0.00) FROM lancamentos")
                .setParameter("inicio", inicio).setParameter("fim", fim).getSingleResult();
    }

    private static class Soma {
        private BigDecimal valor = BigDecimal.ZERO.setScale(2);
        private long vendas;

        void somar(BigDecimal outro, long quantas) {
            valor = valor.add(outro);
            vendas += quantas;
        }
    }
}
