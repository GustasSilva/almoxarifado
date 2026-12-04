package com.almoxarifado.produto.entity;

import com.almoxarifado.categoria.entity.Categoria;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "produtos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Produto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String codigo;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 500)
    private String descricao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    @Enumerated(EnumType.STRING)
    @Column(name = "unidade_medida", nullable = false)
    private UnidadeMedida unidadeMedida;

    @Enumerated(EnumType.STRING)
    @Column(name = "unidade_compra", nullable = false)
    private UnidadeMedida unidadeCompra;

    /** Quantas unidades de estoque vêm em uma unidade de compra (CX 100 -> 100). */
    @Column(name = "fator_conversao", nullable = false, precision = 12, scale = 4)
    @Builder.Default
    private BigDecimal fatorConversao = BigDecimal.ONE;

    @Column(length = 8)
    private String ncm;

    @Column(length = 7)
    private String cest;

    /** Origem da mercadoria na NF-e, de 0 a 8. */
    @Column(nullable = false)
    @Builder.Default
    private Integer origem = 0;

    @Column(unique = true, length = 14)
    private String gtin;

    @Column(name = "sujeito_st", nullable = false)
    @Builder.Default
    private Boolean sujeitoSt = false;

    @Column(name = "peso_kg", precision = 10, scale = 4)
    private BigDecimal pesoKg;

    @Column(name = "estoque_atual", nullable = false, precision = 10, scale = 3)
    @Builder.Default
    private BigDecimal estoqueAtual = BigDecimal.ZERO;

    /** Separado para vendas confirmadas e ainda não faturadas. */
    @Column(name = "estoque_reservado", nullable = false, precision = 10, scale = 3)
    @Builder.Default
    private BigDecimal estoqueReservado = BigDecimal.ZERO;

    @Column(name = "estoque_minimo", nullable = false, precision = 10, scale = 3)
    @Builder.Default
    private BigDecimal estoqueMinimo = BigDecimal.ZERO;

    @Column(name = "preco_custo", precision = 15, scale = 4)
    private BigDecimal precoCusto;

    @Column(name = "preco_venda", precision = 15, scale = 4)
    private BigDecimal precoVenda;

    @Column(nullable = false)
    @Builder.Default
    private Boolean ativo = true;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @UpdateTimestamp
    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @PrePersist
    void preencherUnidadeCompra() {
        if (unidadeCompra == null) unidadeCompra = unidadeMedida;
    }

    /** O que ainda pode ser vendido: físico menos o reservado. */
    public BigDecimal getEstoqueDisponivel() {
        return estoqueAtual.subtract(estoqueReservado);
    }

    public boolean estaBaixoEstoqueMinimo() {
        return estoqueAtual.compareTo(estoqueMinimo) < 0;
    }
}
