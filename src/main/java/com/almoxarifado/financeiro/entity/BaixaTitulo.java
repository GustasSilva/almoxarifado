package com.almoxarifado.financeiro.entity;

import com.almoxarifado.auth.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Pagamento, parcial ou total, ou abatimento de devolução. Estornada, deixa de contar. */
@Entity
@Table(name = "titulos_baixas")
@Getter
@Setter
public class BaixaTitulo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "titulo_id", nullable = false, updatable = false)
    private Titulo titulo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoBaixa tipo;

    @Column(nullable = false)
    private LocalDate data;

    /** Quanto abate do título. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal juros = BigDecimal.ZERO;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal desconto = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    private MeioPagamento meio;

    @Column(length = 200)
    private String observacao;

    @Column(name = "caixa_movimento_id")
    private Long caixaMovimentoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "estornada_em")
    private LocalDateTime estornadaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estornada_por")
    private Usuario estornadaPor;

    /** O que abate do título: o pago mais o desconto. */
    public BigDecimal getAbatido() {
        return valor.add(desconto);
    }
}
