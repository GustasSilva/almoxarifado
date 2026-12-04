package com.almoxarifado.financeiro.entity;

import com.almoxarifado.auth.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Entrada ou saída de dinheiro no caixa. Valor positivo entra, negativo sai. */
@Entity
@Table(name = "caixa_movimentos")
@Getter
@Setter
public class CaixaMovimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "caixa_id", updatable = false)
    private Long caixaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TipoMovimentoCaixa tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MeioPagamento meio;

    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false, length = 200)
    private String descricao;

    @Column(name = "venda_id", updatable = false)
    private Long vendaId;

    @Column(name = "titulo_id", updatable = false)
    private Long tituloId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;
}
