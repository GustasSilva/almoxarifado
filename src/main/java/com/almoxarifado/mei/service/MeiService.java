package com.almoxarifado.mei.service;

import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.mei.dto.PainelMeiResponse;
import com.almoxarifado.mei.dto.PainelMeiResponse.Faixa;
import com.almoxarifado.mei.dto.PainelMeiResponse.FaixaCompras;
import com.almoxarifado.mei.entity.LimiteMei;
import com.almoxarifado.mei.repository.LimiteMeiRepository;
import com.almoxarifado.shared.exception.BusinessException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Painel do MEI. O teto vem da tabela limites_mei; no ano de abertura é proporcional aos meses
 * (fração de mês conta como mês inteiro). Passar até 20% tira do MEI em 1º de janeiro seguinte;
 * mais de 20%, retroage a janeiro ou ao início da atividade.
 */
@Service
@RequiredArgsConstructor
public class MeiService {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final LimiteMeiRepository limiteRepository;
    private final EmpresaRepository empresaRepository;
    private final EntityManager em;

    /** Sem ano informado: o corrente, ou o de abertura se a loja ainda não abriu. */
    @Transactional(readOnly = true)
    public int anoPadrao() {
        int hoje = LocalDate.now().getYear();
        return empresaRepository.findById(Empresa.ID)
                .map(e -> Math.max(hoje, e.getDataInicioAtividade().getYear()))
                .orElse(hoje);
    }

    @Transactional(readOnly = true)
    public PainelMeiResponse painel(int ano) {
        Empresa empresa = empresaRepository.findById(Empresa.ID)
                .orElseThrow(() -> new BusinessException("Cadastre os dados da empresa, com a data de abertura, para ver o painel."));
        LocalDate inicio = empresa.getDataInicioAtividade();
        if (ano < inicio.getYear()) {
            throw new BusinessException("A empresa começou em " + inicio.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ".");
        }
        boolean anoDeInicio = ano == inicio.getYear();
        int mesInicial = anoDeInicio ? inicio.getMonthValue() : 1;
        int meses = 13 - mesInicial;

        LimiteMei limiteMei = limiteRepository.findFirstByAnoLessThanEqualOrderByAnoDesc(ano)
                .or(limiteRepository::findFirstByOrderByAnoAsc)
                .orElseThrow(() -> new BusinessException("Tabela de limites do MEI vazia."));
        BigDecimal limite = limiteMei.getValorAnual().multiply(BigDecimal.valueOf(meses))
                .divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);

        List<PainelMeiResponse.Mes> mensal = mensal(ano);
        BigDecimal receita = soma(mensal.stream().map(PainelMeiResponse.Mes::receita).toList());
        BigDecimal compras = soma(mensal.stream().map(PainelMeiResponse.Mes::compras).toList());

        BigDecimal percentual = percentual(receita, limite);
        BigDecimal projecao = null;
        LocalDate hoje = LocalDate.now();
        if (hoje.getYear() == ano && hoje.getMonthValue() >= mesInicial) {
            int decorridos = hoje.getMonthValue() - mesInicial + 1;
            projecao = receita.multiply(BigDecimal.valueOf(meses)).divide(BigDecimal.valueOf(decorridos), 2, RoundingMode.HALF_UP);
        }
        BigDecimal percentualCompras = receita.signum() > 0 ? percentual(compras, receita) : null;
        FaixaCompras faixaCompras = FaixaCompras.NORMAL;
        if (percentualCompras != null) {
            faixaCompras = percentualCompras.compareTo(BigDecimal.valueOf(80)) > 0 ? FaixaCompras.PASSOU
                    : percentualCompras.compareTo(BigDecimal.valueOf(70)) >= 0 ? FaixaCompras.ATENCAO : FaixaCompras.NORMAL;
        } else if (compras.signum() > 0) {
            faixaCompras = FaixaCompras.PASSOU;
        }

        return new PainelMeiResponse(ano, empresa.getRegime(), inicio, anoDeInicio, mesInicial, meses,
                limiteMei.getValorAnual(), limiteMei.getFonte(), limiteMei.getAno() != ano, limite,
                receita, percentual, faixa(percentual), limite.subtract(receita), projecao,
                compras, percentualCompras, !anoDeInicio, faixaCompras, mensal);
    }

    /**
     * Receita e compras de cada mês do ano.
     * Venda conta no mês do faturamento; devolução, no mês em que voltou, pelo valor líquido do desconto.
     * Compras: notas de entrada pela emissão e compras lançadas à mão, sem nota.
     */
    @Transactional(readOnly = true)
    public List<PainelMeiResponse.Mes> mensal(int ano) {
        var inicio = LocalDate.of(ano, 1, 1).atStartOfDay();
        var fim = inicio.plusYears(1);
        BigDecimal[][] valores = new BigDecimal[13][5];
        for (BigDecimal[] linha : valores) java.util.Arrays.fill(linha, BigDecimal.ZERO);

        List<?> vendas = em.createNativeQuery("""
                SELECT CAST(EXTRACT(MONTH FROM v.faturado_em) AS INTEGER), COALESCE(v.documento, 'SEM_NOTA') = 'SEM_NOTA',
                       SUM(v.total)
                FROM vendas v
                WHERE v.status IN ('FATURADA', 'ENTREGUE') AND v.faturado_em >= :inicio AND v.faturado_em < :fim
                GROUP BY 1, 2
                """).setParameter("inicio", inicio).setParameter("fim", fim).getResultList();
        for (Object o : vendas) {
            Object[] l = (Object[]) o;
            valores[((Number) l[0]).intValue()][(Boolean) l[1] ? 0 : 1] = (BigDecimal) l[2];
        }

        List<?> devolucoes = em.createNativeQuery("""
                SELECT CAST(EXTRACT(MONTH FROM m.criado_em) AS INTEGER), COALESCE(v.documento, 'SEM_NOTA') = 'SEM_NOTA',
                       SUM(ROUND(m.quantidade * m.preco_unitario * v.total / NULLIF(v.subtotal, 0), 2))
                FROM movimentacoes m JOIN vendas v ON v.id = m.venda_id
                WHERE m.motivo = 'DEVOLUCAO_CLIENTE' AND m.criado_em >= :inicio AND m.criado_em < :fim
                GROUP BY 1, 2
                """).setParameter("inicio", inicio).setParameter("fim", fim).getResultList();
        for (Object o : devolucoes) {
            Object[] l = (Object[]) o;
            if (l[2] == null) continue;
            valores[((Number) l[0]).intValue()][(Boolean) l[1] ? 2 : 3] = (BigDecimal) l[2];
        }

        List<?> notas = em.createNativeQuery("""
                SELECT CAST(EXTRACT(MONTH FROM n.data_emissao) AS INTEGER), SUM(n.valor_total)
                FROM notas_entrada n
                WHERE n.data_emissao >= :inicio AND n.data_emissao < :fim
                GROUP BY 1
                """).setParameter("inicio", inicio.toLocalDate()).setParameter("fim", fim.toLocalDate()).getResultList();
        List<?> manuais = em.createNativeQuery("""
                SELECT CAST(EXTRACT(MONTH FROM m.criado_em) AS INTEGER), SUM(ROUND(m.quantidade * m.preco_unitario, 2))
                FROM movimentacoes m
                WHERE m.motivo = 'COMPRA' AND m.nota_entrada_id IS NULL AND m.preco_unitario IS NOT NULL
                  AND m.criado_em >= :inicio AND m.criado_em < :fim
                GROUP BY 1
                """).setParameter("inicio", inicio).setParameter("fim", fim).getResultList();
        for (List<?> lista : List.of(notas, manuais)) {
            for (Object o : lista) {
                Object[] l = (Object[]) o;
                if (l[1] == null) continue;
                int mes = ((Number) l[0]).intValue();
                valores[mes][4] = valores[mes][4].add((BigDecimal) l[1]);
            }
        }

        List<PainelMeiResponse.Mes> mensal = new ArrayList<>();
        for (int mes = 1; mes <= 12; mes++) {
            BigDecimal[] v = valores[mes];
            BigDecimal sem = v[0].subtract(v[2]).setScale(2, RoundingMode.HALF_UP);
            BigDecimal com = v[1].subtract(v[3]).setScale(2, RoundingMode.HALF_UP);
            mensal.add(new PainelMeiResponse.Mes(mes, sem, com, v[2].add(v[3]).setScale(2, RoundingMode.HALF_UP),
                    sem.add(com), v[4].setScale(2, RoundingMode.HALF_UP)));
        }
        return mensal;
    }

    public static Faixa faixa(BigDecimal percentual) {
        if (percentual.compareTo(BigDecimal.valueOf(120)) > 0) return Faixa.PASSOU_MUITO;
        if (percentual.compareTo(CEM) > 0) return Faixa.PASSOU;
        if (percentual.compareTo(BigDecimal.valueOf(90)) >= 0) return Faixa.PERTO;
        if (percentual.compareTo(BigDecimal.valueOf(70)) >= 0) return Faixa.ATENCAO;
        return Faixa.NORMAL;
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal todo) {
        if (todo.signum() == 0) return BigDecimal.ZERO.setScale(1);
        return parte.multiply(CEM).divide(todo, 1, RoundingMode.HALF_UP);
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }
}
