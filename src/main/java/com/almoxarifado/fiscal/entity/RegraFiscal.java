package com.almoxarifado.fiscal.entity;

import com.almoxarifado.empresa.entity.RegimeTributario;
import jakarta.persistence.*;
import lombok.Getter;

/** Linha da tabela fiscal: diz qual CSOSN e CFOP usar. Só leitura; muda por migração. */
@Entity
@Table(name = "regras_fiscais")
@Getter
public class RegraFiscal {

    @Id
    private Long id;

    @Enumerated(EnumType.STRING)
    private RegimeTributario regime;

    @Enumerated(EnumType.STRING)
    private OperacaoFiscal operacao;

    @Enumerated(EnumType.STRING)
    private Destino destino;

    @Enumerated(EnumType.STRING)
    private ModeloDocumento modelo;

    /** Nulo: vale para item com e sem ST. */
    @Column(name = "sujeito_st")
    private Boolean sujeitoSt;

    private String csosn;

    private String cfop;

    @Column(name = "cst_pis_cofins")
    private String cstPisCofins;

    /** Norma de onde a regra saiu. */
    private String fonte;
}
