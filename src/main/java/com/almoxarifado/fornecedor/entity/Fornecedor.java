package com.almoxarifado.fornecedor.entity;

import com.almoxarifado.shared.endereco.Endereco;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "fornecedores")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Fornecedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "razao_social", nullable = false, length = 150)
    private String razaoSocial;

    @Column(unique = true, length = 14)
    private String cnpj;

    @Column(name = "inscricao_estadual", length = 14)
    private String inscricaoEstadual;

    @Column(length = 100)
    private String contato;

    @Column(length = 20)
    private String telefone;

    @Column(length = 150)
    private String email;

    @Embedded
    private Endereco endereco;

    @Column(nullable = false)
    @Builder.Default
    private Boolean ativo = true;

    @CreationTimestamp
    @Column(name = "criado_em", updatable = false)
    private LocalDateTime criadoEm;

    @UpdateTimestamp
    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;
}
