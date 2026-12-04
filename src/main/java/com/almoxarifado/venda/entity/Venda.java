package com.almoxarifado.venda.entity;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.cliente.entity.Cliente;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "vendas")
@Getter
@Setter
public class Venda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private Long numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusVenda status = StatusVenda.ORCAMENTO;

    /** Venda rápida no balcão: nasce faturada e entregue. */
    @Column(nullable = false)
    private Boolean balcao = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false)
    private FormaPagamento formaPagamento;

    @Column(name = "prazo_dias")
    private Integer prazoDias;

    /** Venda a prazo: quantas parcelas, uma a cada prazoDias. */
    private Integer parcelas;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal desconto = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "valido_ate")
    private LocalDate validoAte;

    @Column(length = 500)
    private String observacao;

    @Enumerated(EnumType.STRING)
    private DocumentoVenda documento;

    @Column(name = "chave_nota", unique = true, length = 44)
    private String chaveNota;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criado_por", nullable = false)
    private Usuario criadoPor;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "confirmado_em")
    private LocalDateTime confirmadoEm;

    @Column(name = "faturado_em")
    private LocalDateTime faturadoEm;

    @Column(name = "entregue_em")
    private LocalDateTime entregueEm;

    @Column(name = "cancelado_em")
    private LocalDateTime canceladoEm;

    @OneToMany(mappedBy = "venda", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem")
    private List<VendaItem> itens = new ArrayList<>();

    /**
     * Valor líquido de uma quantidade do item, com o desconto da venda rateado pelo valor:
     * é o que conta na receita e o que volta ao cliente na devolução.
     */
    public BigDecimal valorLiquido(VendaItem item, BigDecimal quantidade) {
        BigDecimal bruto = quantidade.multiply(item.getPrecoUnitario());
        if (subtotal.signum() == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return bruto.multiply(total).divide(subtotal, 2, java.math.RoundingMode.HALF_UP);
    }
}
