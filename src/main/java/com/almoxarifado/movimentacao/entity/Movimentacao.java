package com.almoxarifado.movimentacao.entity;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.fornecedor.entity.Fornecedor;
import com.almoxarifado.produto.entity.Produto;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Entity
@Table(name = "movimentacoes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Movimentacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoMovimentacao tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MotivoMovimentacao motivo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal quantidade;

    @Column(name = "preco_unitario", precision = 15, scale = 4)
    private BigDecimal precoUnitario;

    @Column(name = "valor_total", precision = 15, scale = 2)
    private BigDecimal valorTotal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(length = 500)
    private String observacao;

    @Column(name = "numero_documento", length = 50)
    private String numeroDocumento;

    /** Nota de entrada que gerou a movimentação, quando veio do XML. */
    @Column(name = "nota_entrada_id")
    private Long notaEntradaId;

    /** Venda que gerou a movimentação: baixa no faturamento ou devolução do cliente. */
    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "estoque_antes", precision = 10, scale = 3)
    private BigDecimal estoqueAntes;

    @Column(name = "estoque_depois", precision = 10, scale = 3)
    private BigDecimal estoqueDepois;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @PrePersist
    public void calcularValorTotal() {
        if (quantidade != null && precoUnitario != null) {
            this.valorTotal = quantidade.multiply(precoUnitario).setScale(2, RoundingMode.HALF_UP);
        }
    }
}
