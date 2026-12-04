package com.almoxarifado.entrada.entity;

import com.almoxarifado.fornecedor.entity.Fornecedor;
import com.almoxarifado.produto.entity.Produto;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * De-para gravado a cada lançamento: na próxima nota do mesmo fornecedor, o item com esse código
 * e essa unidade já vem ligado ao produto, com o mesmo fator.
 */
@Entity
@Table(name = "produtos_fornecedor")
@Getter
@Setter
public class ProdutoFornecedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id", nullable = false)
    private Fornecedor fornecedor;

    @Column(name = "codigo_fornecedor", nullable = false, length = 60)
    private String codigoFornecedor;

    @Column(nullable = false, length = 6)
    private String unidade;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal fator;

    @UpdateTimestamp
    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;
}
