package com.almoxarifado.financeiro.entity;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.fornecedor.entity.Fornecedor;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Conta a receber ou a pagar, uma por parcela. */
@Entity
@Table(name = "titulos")
@Getter
@Setter
public class Titulo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TipoTitulo tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusTitulo status = StatusTitulo.ABERTO;

    @Column(nullable = false, length = 200)
    private String descricao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    @Column(name = "venda_id", updatable = false)
    private Long vendaId;

    @Column(name = "nota_entrada_id", updatable = false)
    private Long notaEntradaId;

    @Column(nullable = false)
    private Integer parcela = 1;

    @Column(name = "total_parcelas", nullable = false)
    private Integer totalParcelas = 1;

    @Column(length = 60)
    private String documento;

    @Column(nullable = false)
    private LocalDate emissao;

    @Column(nullable = false)
    private LocalDate vencimento;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "valor_baixado", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorBaixado = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criado_por", nullable = false, updatable = false)
    private Usuario criadoPor;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "quitado_em")
    private LocalDate quitadoEm;

    @Column(name = "cancelado_em")
    private LocalDateTime canceladoEm;

    @OneToMany(mappedBy = "titulo", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<BaixaTitulo> baixas = new ArrayList<>();

    public BigDecimal getSaldo() {
        return status == StatusTitulo.CANCELADO ? BigDecimal.ZERO : valor.subtract(valorBaixado);
    }

    public boolean isVencido() {
        return status == StatusTitulo.ABERTO && vencimento.isBefore(LocalDate.now());
    }

    public boolean temBaixaAtiva() {
        return baixas.stream().anyMatch(b -> b.getEstornadaEm() == null);
    }
}
