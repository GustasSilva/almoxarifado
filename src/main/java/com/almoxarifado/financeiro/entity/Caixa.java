package com.almoxarifado.financeiro.entity;

import com.almoxarifado.auth.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Caixa do balcão, da abertura ao fechamento. Só um aberto por vez. */
@Entity
@Table(name = "caixas")
@Getter
@Setter
public class Caixa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusCaixa status = StatusCaixa.ABERTO;

    @Column(name = "valor_inicial", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorInicial;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aberto_por", nullable = false, updatable = false)
    private Usuario abertoPor;

    @Column(name = "aberto_em", nullable = false, updatable = false)
    private LocalDateTime abertoEm = LocalDateTime.now();

    @Column(name = "valor_esperado", precision = 15, scale = 2)
    private BigDecimal valorEsperado;

    @Column(name = "valor_contado", precision = 15, scale = 2)
    private BigDecimal valorContado;

    @Column(length = 300)
    private String observacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fechado_por")
    private Usuario fechadoPor;

    @Column(name = "fechado_em")
    private LocalDateTime fechadoEm;
}
