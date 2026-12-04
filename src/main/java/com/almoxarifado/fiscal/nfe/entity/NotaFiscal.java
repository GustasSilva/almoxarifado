package com.almoxarifado.fiscal.nfe.entity;

import com.almoxarifado.auth.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** NF-e emitida pelo sistema. Guarda o pedido, a resposta da SEFAZ, o XML e o DANFE. */
@Entity
@Table(name = "notas_fiscais")
@Getter
@Setter
public class NotaFiscal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false, length = 50)
    private String referencia;

    @Column(name = "venda_id", nullable = false, updatable = false)
    private Long vendaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FinalidadeNota finalidade;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusNotaFiscal status = StatusNotaFiscal.PROCESSANDO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AmbienteFiscal ambiente;

    @Column(nullable = false, length = 20)
    private String provedor;

    @Column(nullable = false, length = 150)
    private String destinatario;

    @Column(name = "email_destino", length = 150)
    private String emailDestino;

    @Column(length = 300)
    private String observacao;

    @Column(name = "valor_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorTotal;

    private Integer numero;

    private Integer serie;

    @Column(unique = true, length = 44)
    private String chave;

    @Column(length = 20)
    private String protocolo;

    @Column(length = 2000)
    private String mensagem;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String requisicao;

    @Column(name = "caminho_xml", length = 300)
    private String caminhoXml;

    @Column(name = "caminho_danfe", length = 300)
    private String caminhoDanfe;

    @Column(columnDefinition = "TEXT")
    private String xml;

    @Basic(fetch = FetchType.LAZY)
    private byte[] danfe;

    @Column(name = "enviada_em")
    private LocalDateTime enviadaEm;

    @Column(name = "proxima_consulta")
    private LocalDateTime proximaConsulta;

    @Column(nullable = false)
    private Integer consultas = 0;

    @Column(name = "email_enviado_em")
    private LocalDateTime emailEnviadoEm;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criado_por", nullable = false, updatable = false)
    private Usuario criadoPor;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "autorizada_em")
    private LocalDateTime autorizadaEm;

    @Column(name = "cancelada_em")
    private LocalDateTime canceladaEm;

    /** Só na devolução: id do item da venda e quantidade que volta. */
    @ElementCollection
    @CollectionTable(name = "notas_fiscais_itens_devolucao", joinColumns = @JoinColumn(name = "nota_fiscal_id"))
    @MapKeyColumn(name = "venda_item_id")
    @Column(name = "quantidade", precision = 10, scale = 3)
    private Map<Long, BigDecimal> itensDevolvidos = new HashMap<>();

    @OneToMany(mappedBy = "nota", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<EventoNotaFiscal> eventos = new ArrayList<>();
}
