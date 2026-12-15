package com.almoxarifado.gestao.service;

import com.almoxarifado.gestao.dto.AnaliseProdutosResponse;
import com.almoxarifado.gestao.dto.AnaliseProdutosResponse.Classe;
import com.almoxarifado.gestao.dto.SugestaoCompraResponse;
import com.almoxarifado.gestao.dto.SugestaoCompraResponse.Motivo;
import com.almoxarifado.shared.exception.BusinessException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Análise do que vende e do que falta. Só lê: nada aqui muda estoque, preço ou venda. */
@Service
@RequiredArgsConstructor
public class GestaoService {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal LIMITE_A = BigDecimal.valueOf(80);
    private static final BigDecimal LIMITE_B = BigDecimal.valueOf(95);
    /** Vendas olhadas para calcular a média da sugestão de compra. */
    private static final int DIAS_DA_MEDIA = 90;
    /** Produto novo divide por pelo menos 30 dias: um dia bom não vira pedido de um mês. */
    private static final int MINIMO_DE_DIAS = 30;

    /**
     * Vendido e devolvido por produto entre :inicio e :fim. A venda conta no faturamento, pelo valor do item com o
     * desconto rateado; a devolução, no dia em que voltou, com o custo que o item tinha na venda. Custo zero conta
     * como não informado: daria margem de 100%.
     */
    private static final String VENDAS_POR_PRODUTO = """
            vendido AS (
                SELECT i.produto_id, SUM(i.quantidade) AS quantidade,
                       SUM(i.valor_total * v.total / NULLIF(v.subtotal, 0)) AS receita,
                       SUM(i.quantidade * i.custo_unitario) AS custo,
                       BOOL_OR(COALESCE(i.custo_unitario, 0) = 0) AS sem_custo
                FROM vendas_itens i JOIN vendas v ON v.id = i.venda_id
                WHERE v.status IN ('FATURADA', 'ENTREGUE') AND v.faturado_em >= :inicio AND v.faturado_em < :fim
                GROUP BY i.produto_id
            ),
            devolvido AS (
                SELECT m.produto_id, SUM(m.quantidade) AS quantidade,
                       SUM(ROUND(m.quantidade * m.preco_unitario * v.total / NULLIF(v.subtotal, 0), 2)) AS receita,
                       SUM(m.quantidade * c.custo) AS custo,
                       BOOL_OR(COALESCE(c.custo, 0) = 0) AS sem_custo
                FROM movimentacoes m JOIN vendas v ON v.id = m.venda_id
                LEFT JOIN LATERAL (SELECT AVG(i.custo_unitario) AS custo FROM vendas_itens i
                                   WHERE i.venda_id = m.venda_id AND i.produto_id = m.produto_id) c ON TRUE
                WHERE m.motivo = 'DEVOLUCAO_CLIENTE' AND m.criado_em >= :inicio AND m.criado_em < :fim
                GROUP BY m.produto_id
            )""";

    private final EntityManager em;

    // ---- curva ABC, margem e giro ----

    /** Datas inclusivas. Sem período, os últimos 90 dias. */
    @Transactional(readOnly = true)
    public AnaliseProdutosResponse analise(LocalDate de, LocalDate ate) {
        LocalDate hoje = LocalDate.now();
        LocalDate fim = ate == null ? hoje : ate;
        LocalDate inicio = de == null ? fim.minusDays(DIAS_DA_MEDIA - 1) : de;
        if (inicio.isAfter(fim)) {
            throw new BusinessException("A data inicial é depois da final.");
        }
        if (inicio.isAfter(hoje)) {
            throw new BusinessException("Esse período ainda não começou.");
        }
        LocalDateTime agora = LocalDateTime.now();
        LocalDateTime limite = fim.plusDays(1).atStartOfDay();
        // O estoque de hoje só diz quanto dura no ritmo de agora
        boolean atual = !fim.isBefore(hoje);
        long diasDoPeriodo = dias(inicio, atual ? hoje : fim);

        @SuppressWarnings("unchecked")
        List<Tuple> linhas = em.createNativeQuery("WITH " + VENDAS_POR_PRODUTO + """
                ,
                -- Saldo no começo do período e depois de cada movimentação, para a média ponderada pelo tempo
                pontos AS (
                    (SELECT DISTINCT ON (m.produto_id) m.produto_id, CAST(:inicio AS TIMESTAMP) AS quando,
                            CAST(0 AS BIGINT) AS ordem, m.estoque_depois AS saldo
                     FROM movimentacoes m
                     WHERE m.criado_em < :inicio AND m.estoque_depois IS NOT NULL
                     ORDER BY m.produto_id, m.criado_em DESC, m.id DESC)
                    UNION ALL
                    SELECT m.produto_id, m.criado_em, m.id, m.estoque_depois FROM movimentacoes m
                    WHERE m.criado_em >= :inicio AND m.criado_em < :corte AND m.estoque_depois IS NOT NULL
                ),
                trechos AS (
                    SELECT produto_id, saldo, quando,
                           EXTRACT(EPOCH FROM LEAD(quando, 1, CAST(:corte AS TIMESTAMP))
                               OVER (PARTITION BY produto_id ORDER BY quando, ordem) - quando) AS segundos
                    FROM pontos
                ),
                estoque AS (
                    SELECT produto_id, SUM(saldo * segundos) / NULLIF(SUM(segundos), 0) AS medio,
                           TO_CHAR(MIN(quando), 'YYYY-MM-DD') AS desde
                    FROM trechos GROUP BY produto_id
                ),
                ultima_venda AS (
                    SELECT i.produto_id, MAX(v.faturado_em) AS quando
                    FROM vendas_itens i JOIN vendas v ON v.id = i.venda_id
                    WHERE v.status IN ('FATURADA', 'ENTREGUE') GROUP BY i.produto_id
                ),
                ultima_compra AS (
                    SELECT produto_id, MAX(criado_em) AS quando FROM movimentacoes WHERE motivo = 'COMPRA' GROUP BY produto_id
                )
                SELECT p.id, p.codigo, p.nome, p.unidade_medida AS unidade, c.nome AS categoria,
                       p.estoque_atual, p.estoque_atual - p.estoque_reservado AS disponivel,
                       ROUND(p.estoque_atual * p.preco_custo, 2) AS valor_estoque,
                       (v.produto_id IS NOT NULL OR d.produto_id IS NOT NULL) AS vendeu,
                       COALESCE(v.quantidade, 0) - COALESCE(d.quantidade, 0) AS quantidade,
                       COALESCE(v.receita, 0) - COALESCE(d.receita, 0) AS receita,
                       COALESCE(v.custo, 0) - COALESCE(d.custo, 0) AS custo,
                       COALESCE(v.sem_custo, FALSE) OR COALESCE(d.sem_custo, FALSE) AS sem_custo,
                       e.medio, e.desde,
                       TO_CHAR(uv.quando, 'YYYY-MM-DD') AS ultima_venda, TO_CHAR(uc.quando, 'YYYY-MM-DD') AS ultima_compra
                FROM produtos p
                LEFT JOIN categorias c ON c.id = p.categoria_id
                LEFT JOIN vendido v ON v.produto_id = p.id
                LEFT JOIN devolvido d ON d.produto_id = p.id
                LEFT JOIN estoque e ON e.produto_id = p.id
                LEFT JOIN ultima_venda uv ON uv.produto_id = p.id
                LEFT JOIN ultima_compra uc ON uc.produto_id = p.id
                WHERE v.produto_id IS NOT NULL OR d.produto_id IS NOT NULL OR (p.ativo AND p.estoque_atual > 0)
                """, Tuple.class)
                .setParameter("inicio", inicio.atStartOfDay())
                .setParameter("fim", limite)
                .setParameter("corte", limite.isAfter(agora) ? agora : limite)
                .getResultList();

        List<Tuple> vendidos = linhas.stream().filter(t -> t.get("vendeu", Boolean.class))
                .sorted(Comparator.comparing((Tuple t) -> decimal(t, "receita")).reversed()
                        .thenComparing(t -> t.get("nome", String.class)))
                .toList();
        // Produto que no período só teve devolução fica negativo e não entra na conta da participação
        BigDecimal base = vendidos.stream().map(t -> decimal(t, "receita").max(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<AnaliseProdutosResponse.Item> itens = new ArrayList<>();
        BigDecimal antes = BigDecimal.ZERO;
        for (Tuple t : vendidos) {
            BigDecimal receitaExata = decimal(t, "receita");
            BigDecimal acumulado = antes.add(receitaExata.max(BigDecimal.ZERO));
            boolean semCusto = t.get("sem_custo", Boolean.class);
            BigDecimal receita = centavos(receitaExata);
            BigDecimal custo = semCusto ? null : centavos(decimal(t, "custo"));
            BigDecimal margem = semCusto ? null : receita.subtract(custo);
            BigDecimal quantidade = decimal(t, "quantidade");
            BigDecimal medio = decimal(t, "medio");
            BigDecimal disponivel = decimal(t, "disponivel");
            itens.add(new AnaliseProdutosResponse.Item(
                    t.get("id", Number.class).longValue(), t.get("codigo", String.class), t.get("nome", String.class),
                    t.get("unidade", String.class), t.get("categoria", String.class),
                    receitaExata.signum() > 0 ? classe(antes, base) : Classe.C,
                    quantidade, receita,
                    percentual(receitaExata.max(BigDecimal.ZERO), base), percentual(acumulado, base),
                    custo, margem, margem == null || receita.signum() <= 0 ? null : percentual(margem, receita),
                    medio.signum() > 0 && quantidade.signum() > 0 ? quantidade.divide(medio, 1, RoundingMode.HALF_UP) : null,
                    disponivel,
                    atual ? cobertura(disponivel, quantidade, diasDaMedia(data(t, "desde"), hoje, diasDoPeriodo)) : null));
            antes = acumulado;
        }

        List<AnaliseProdutosResponse.Parado> parados = linhas.stream()
                .filter(t -> !t.get("vendeu", Boolean.class))
                .map(t -> new AnaliseProdutosResponse.Parado(
                        t.get("id", Number.class).longValue(), t.get("codigo", String.class), t.get("nome", String.class),
                        t.get("unidade", String.class), decimal(t, "estoque_atual"), t.get("valor_estoque", BigDecimal.class),
                        data(t, "ultima_venda"), data(t, "ultima_compra")))
                .sorted(Comparator.comparing(AnaliseProdutosResponse.Parado::valorEstoque,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(AnaliseProdutosResponse.Parado::nome))
                .toList();

        List<AnaliseProdutosResponse.ResumoClasse> classes = new ArrayList<>();
        for (Classe classe : Classe.values()) {
            var daClasse = itens.stream().filter(i -> i.classe() == classe).toList();
            BigDecimal receita = soma(daClasse.stream().map(AnaliseProdutosResponse.Item::receita).toList());
            classes.add(new AnaliseProdutosResponse.ResumoClasse(classe, daClasse.size(), receita,
                    percentual(receita, base), margemPercentual(daClasse)));
        }

        var comCusto = itens.stream().filter(i -> i.custo() != null).toList();
        BigDecimal receita = centavos(vendidos.stream().map(t -> decimal(t, "receita")).reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal custo = soma(comCusto.stream().map(AnaliseProdutosResponse.Item::custo).toList());
        BigDecimal receitaComCusto = soma(comCusto.stream().map(AnaliseProdutosResponse.Item::receita).toList());
        return new AnaliseProdutosResponse(inicio, fim, primeiraVenda(), receita,
                custo, receitaComCusto.subtract(custo), margemPercentual(itens),
                soma(itens.stream().filter(i -> i.custo() == null).map(AnaliseProdutosResponse.Item::receita).toList()),
                classes, itens, parados,
                soma(parados.stream().map(AnaliseProdutosResponse.Parado::valorEstoque)
                        .filter(java.util.Objects::nonNull).toList()));
    }

    // ---- sugestão de compra ----

    /**
     * Entra na lista o produto ativo com o disponível abaixo do mínimo, e o que não tem mínimo cadastrado mas vendeu
     * e acabou. A quantidade repõe o mínimo e mais as vendas dos próximos dias, arredondada para a embalagem de compra.
     * O que está acima do mínimo e não dura o prazo vai separado, como aviso.
     */
    @Transactional(readOnly = true)
    public SugestaoCompraResponse sugestaoDeCompra(int dias) {
        if (dias < 1 || dias > 180) {
            throw new BusinessException("Informe de 1 a 180 dias.");
        }
        LocalDate hoje = LocalDate.now();
        LocalDate inicio = hoje.minusDays(DIAS_DA_MEDIA - 1);
        @SuppressWarnings("unchecked")
        List<Tuple> linhas = em.createNativeQuery("WITH " + VENDAS_POR_PRODUTO + """
                ,
                saldo AS (
                    SELECT p.*, p.estoque_atual - p.estoque_reservado AS disponivel,
                           COALESCE(v.quantidade, 0) - COALESCE(d.quantidade, 0) AS vendido
                    FROM produtos p
                    LEFT JOIN vendido v ON v.produto_id = p.id
                    LEFT JOIN devolvido d ON d.produto_id = p.id
                    WHERE p.ativo
                )
                SELECT s.id, s.codigo, s.nome, s.unidade_medida AS unidade, s.disponivel, s.estoque_minimo AS minimo,
                       s.vendido, s.unidade_compra, s.fator_conversao AS fator,
                       (SELECT TO_CHAR(MIN(m.criado_em), 'YYYY-MM-DD') FROM movimentacoes m WHERE m.produto_id = s.id) AS primeira,
                       f.id AS fornecedor_id, f.razao_social AS fornecedor,
                       COALESCE(u.preco_unitario, s.preco_custo) AS preco, TO_CHAR(u.criado_em, 'YYYY-MM-DD') AS ultima_compra
                FROM saldo s
                LEFT JOIN LATERAL (SELECT m.preco_unitario, m.criado_em FROM movimentacoes m
                                   WHERE m.produto_id = s.id AND m.motivo = 'COMPRA' AND m.preco_unitario > 0
                                   ORDER BY m.criado_em DESC, m.id DESC LIMIT 1) u ON TRUE
                LEFT JOIN LATERAL (SELECT m.fornecedor_id FROM movimentacoes m
                                   WHERE m.produto_id = s.id AND m.motivo = 'COMPRA' AND m.fornecedor_id IS NOT NULL
                                   ORDER BY m.criado_em DESC, m.id DESC LIMIT 1) uf ON TRUE
                LEFT JOIN fornecedores f ON f.id = uf.fornecedor_id
                WHERE s.disponivel < s.estoque_minimo OR s.vendido > 0
                ORDER BY f.razao_social NULLS LAST, s.nome
                """, Tuple.class)
                .setParameter("inicio", inicio.atStartOfDay())
                .setParameter("fim", hoje.plusDays(1).atStartOfDay())
                .getResultList();

        List<SugestaoCompraResponse.Item> itens = new ArrayList<>();
        List<SugestaoCompraResponse.Item> acabamAntes = new ArrayList<>();
        for (Tuple t : linhas) {
            BigDecimal disponivel = decimal(t, "disponivel");
            BigDecimal minimo = decimal(t, "minimo");
            BigDecimal vendido = decimal(t, "vendido").max(BigDecimal.ZERO);
            BigDecimal diasDaMedia = diasDaMedia(data(t, "primeira"), hoje, DIAS_DA_MEDIA);
            // Divide só no fim: a média por dia arredondada pediria uma embalagem a mais
            BigDecimal previsto = vendido.multiply(BigDecimal.valueOf(dias)).divide(diasDaMedia, 3, RoundingMode.HALF_UP);
            Motivo motivo = disponivel.compareTo(minimo) < 0 ? Motivo.ABAIXO_DO_MINIMO
                    : disponivel.signum() <= 0 ? Motivo.ACABOU : Motivo.ACABA_ANTES;
            if (motivo == Motivo.ACABA_ANTES && previsto.compareTo(disponivel) <= 0) continue;
            BigDecimal falta = minimo.add(previsto).subtract(disponivel);
            BigDecimal fator = decimal(t, "fator").signum() > 0 ? decimal(t, "fator") : BigDecimal.ONE;
            BigDecimal embalagens = falta.divide(fator, 0, RoundingMode.CEILING).max(BigDecimal.ONE);
            BigDecimal quantidade = embalagens.multiply(fator);
            BigDecimal preco = t.get("preco", BigDecimal.class);
            if (preco != null && preco.signum() == 0) preco = null;
            Number fornecedorId = t.get("fornecedor_id", Number.class);
            (motivo == Motivo.ACABA_ANTES ? acabamAntes : itens).add(new SugestaoCompraResponse.Item(
                    t.get("id", Number.class).longValue(), t.get("codigo", String.class), t.get("nome", String.class),
                    t.get("unidade", String.class),
                    motivo, disponivel, minimo, vendido.divide(diasDaMedia, 2, RoundingMode.HALF_UP),
                    cobertura(disponivel, vendido, diasDaMedia), quantidade,
                    t.get("unidade_compra", String.class), embalagens,
                    fornecedorId == null ? null : fornecedorId.longValue(), t.get("fornecedor", String.class),
                    preco, data(t, "ultima_compra"),
                    preco == null ? null : centavos(quantidade.multiply(preco))));
        }
        acabamAntes.sort(Comparator.comparing(SugestaoCompraResponse.Item::coberturaDias));
        return new SugestaoCompraResponse(dias,
                soma(itens.stream().map(SugestaoCompraResponse.Item::custoEstimado).filter(java.util.Objects::nonNull).toList()),
                (int) itens.stream().filter(i -> i.custoEstimado() == null).count(), itens, acabamAntes);
    }

    // ---- apoio ----

    /** Pela receita acumulada antes do produto: quem cruza os 80% ainda é A. */
    static Classe classe(BigDecimal acumuladoAntes, BigDecimal total) {
        BigDecimal percentual = acumuladoAntes.multiply(CEM);
        if (percentual.compareTo(LIMITE_A.multiply(total)) < 0) return Classe.A;
        return percentual.compareTo(LIMITE_B.multiply(total)) < 0 ? Classe.B : Classe.C;
    }

    /** A média conta desde a primeira movimentação do produto no período, com pelo menos 30 dias. */
    private static BigDecimal diasDaMedia(LocalDate primeira, LocalDate hoje, long diasDoPeriodo) {
        long observados = primeira == null ? 0 : dias(primeira, hoje);
        return BigDecimal.valueOf(Math.min(Math.max(observados, MINIMO_DE_DIAS), diasDoPeriodo));
    }

    /** Dias de calendário, contando o primeiro e o último. */
    private static long dias(LocalDate de, LocalDate ate) {
        return ChronoUnit.DAYS.between(de, ate) + 1;
    }

    private static Integer cobertura(BigDecimal disponivel, BigDecimal vendido, BigDecimal dias) {
        if (vendido.signum() <= 0) return null;
        return disponivel.max(BigDecimal.ZERO).multiply(dias).divide(vendido, 0, RoundingMode.DOWN).intValue();
    }

    private static BigDecimal margemPercentual(List<AnaliseProdutosResponse.Item> itens) {
        var comCusto = itens.stream().filter(i -> i.custo() != null).toList();
        BigDecimal receita = soma(comCusto.stream().map(AnaliseProdutosResponse.Item::receita).toList());
        BigDecimal margem = soma(comCusto.stream().map(AnaliseProdutosResponse.Item::margem).toList());
        return receita.signum() <= 0 ? null : percentual(margem, receita);
    }

    private LocalDate primeiraVenda() {
        Object data = em.createNativeQuery(
                "SELECT TO_CHAR(MIN(faturado_em), 'YYYY-MM-DD') FROM vendas WHERE status IN ('FATURADA', 'ENTREGUE')").getSingleResult();
        return data == null ? null : LocalDate.parse((String) data);
    }

    private static BigDecimal decimal(Tuple t, String coluna) {
        BigDecimal valor = t.get(coluna, BigDecimal.class);
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private static LocalDate data(Tuple t, String coluna) {
        String valor = t.get(coluna, String.class);
        return valor == null ? null : LocalDate.parse(valor);
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal todo) {
        if (todo.signum() == 0) return BigDecimal.ZERO.setScale(1);
        return parte.multiply(CEM).divide(todo, 1, RoundingMode.HALF_UP);
    }

    private static BigDecimal centavos(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return centavos(valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
