package com.almoxarifado.entrada.entity;

import com.almoxarifado.auth.entity.Usuario;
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

@Entity
@Table(name = "notas_entrada")
@Getter
@Setter
public class NotaEntrada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 44)
    private String chave;

    @Column(nullable = false)
    private Integer numero;

    @Column(nullable = false)
    private Integer serie;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id", nullable = false)
    private Fornecedor fornecedor;

    @Column(name = "valor_produtos", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorProdutos;

    @Column(name = "valor_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorTotal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusNotaEntrada status = StatusNotaEntrada.PENDENTE;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String xml;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "importada_por", nullable = false)
    private Usuario importadaPor;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lancada_por")
    private Usuario lancadaPor;

    @Column(name = "lancada_em")
    private LocalDateTime lancadaEm;

    @OneToMany(mappedBy = "nota", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numeroItem")
    private List<NotaEntradaItem> itens = new ArrayList<>();

    public void adicionar(NotaEntradaItem item) {
        item.setNota(this);
        itens.add(item);
    }
}
