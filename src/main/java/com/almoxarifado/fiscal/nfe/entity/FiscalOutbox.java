package com.almoxarifado.fiscal.nfe.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Pedido de envio de uma nota à API. Nasce na mesma transação da nota; o worker processa. */
@Entity
@Table(name = "fiscal_outbox")
@Getter
@Setter
public class FiscalOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nota_fiscal_id", nullable = false, updatable = false)
    private Long notaFiscalId;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @Column(nullable = false)
    private Integer tentativas = 0;

    @Column(name = "proxima_tentativa", nullable = false)
    private LocalDateTime proximaTentativa = LocalDateTime.now();

    @Column(name = "ultimo_erro", length = 1000)
    private String ultimoErro;

    @Column(name = "processado_em")
    private LocalDateTime processadoEm;
}
