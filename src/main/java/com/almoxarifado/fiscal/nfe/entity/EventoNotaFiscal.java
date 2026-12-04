package com.almoxarifado.fiscal.nfe.entity;

import com.almoxarifado.auth.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Cancelamento ou carta de correção já aceitos pela SEFAZ. */
@Entity
@Table(name = "notas_fiscais_eventos")
@Getter
@Setter
public class EventoNotaFiscal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nota_fiscal_id", nullable = false)
    private NotaFiscal nota;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoEvento tipo;

    private Integer sequencia;

    @Column(nullable = false, length = 1000)
    private String texto;

    @Column(length = 500)
    private String mensagem;

    @Column(name = "caminho_xml", length = 300)
    private String caminhoXml;

    @Column(name = "caminho_pdf", length = 300)
    private String caminhoPdf;

    @Column(columnDefinition = "TEXT")
    private String xml;

    @Basic(fetch = FetchType.LAZY)
    private byte[] pdf;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criado_por", nullable = false)
    private Usuario criadoPor;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;
}
