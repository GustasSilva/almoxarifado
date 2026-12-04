package com.almoxarifado.entrada.entity;

import com.almoxarifado.produto.entity.Produto;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Item como veio no XML, mais o produto da loja e o fator que a conferência escolheu. */
@Entity
@Table(name = "notas_entrada_itens")
@Getter
@Setter
public class NotaEntradaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nota_entrada_id", nullable = false)
    private NotaEntrada nota;

    @Column(name = "numero_item", nullable = false)
    private Integer numeroItem;

    @Column(name = "codigo_fornecedor", nullable = false, length = 60)
    private String codigoFornecedor;

    @Column(nullable = false, length = 120)
    private String descricao;

    @Column(length = 8)
    private String ncm;

    @Column(length = 7)
    private String cest;

    @Column(length = 14)
    private String gtin;

    @Column(nullable = false, length = 4)
    private String cfop;

    private Integer origem;

    /** Unidade do fornecedor (uCom), em texto livre: CX, CT, PC, UN... */
    @Column(nullable = false, length = 6)
    private String unidade;

    @Column(nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario", nullable = false, precision = 21, scale = 10)
    private BigDecimal valorUnitario;

    @Column(name = "valor_produtos", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorProdutos;

    @Column(name = "custo_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal custoTotal;

    /** Sugerido na importação pelo de-para ou pelo GTIN; confirmado no lançamento. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "produto_id")
    private Produto produto;

    /** Quantas unidades do produto vêm em uma unidade do fornecedor. */
    @Column(precision = 12, scale = 4)
    private BigDecimal fator;
}
