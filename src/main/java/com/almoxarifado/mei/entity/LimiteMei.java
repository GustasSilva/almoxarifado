package com.almoxarifado.mei.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Teto anual de receita do MEI, por ano, com a lei de onde veio. */
@Entity
@Table(name = "limites_mei")
@Getter
@Setter
public class LimiteMei {

    @Id
    private Integer ano;

    @Column(name = "valor_anual", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorAnual;

    @Column(nullable = false, length = 200)
    private String fonte;
}
