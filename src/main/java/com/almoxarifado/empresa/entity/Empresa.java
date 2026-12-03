package com.almoxarifado.empresa.entity;

import com.almoxarifado.shared.endereco.Endereco;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Dados do emitente. Existe no máximo uma linha, com id 1. */
@Entity
@Table(name = "empresa")
@Getter
@Setter
public class Empresa {

    public static final Integer ID = 1;

    @Id
    private Integer id = ID;

    @Column(name = "razao_social", nullable = false, length = 150)
    private String razaoSocial;

    @Column(name = "nome_fantasia", length = 150)
    private String nomeFantasia;

    @Column(nullable = false, length = 14)
    private String cnpj;

    @Column(name = "inscricao_estadual", length = 14)
    private String inscricaoEstadual;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RegimeTributario regime;

    /** O teto proporcional do MEI conta a partir desta data. */
    @Column(name = "data_inicio_atividade", nullable = false)
    private LocalDate dataInicioAtividade;

    @Column(length = 20)
    private String telefone;

    @Column(length = 150)
    private String email;

    @Embedded
    private Endereco endereco;

    @UpdateTimestamp
    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;
}
