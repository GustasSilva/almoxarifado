package com.almoxarifado.shared.endereco;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Endereco {

    @Column(length = 8)
    private String cep;

    @Column(length = 60)
    private String logradouro;

    @Column(length = 10)
    private String numero;

    @Column(length = 60)
    private String complemento;

    @Column(length = 60)
    private String bairro;

    @Column(length = 60)
    private String municipio;

    /** Código IBGE do município, exigido na NF-e. */
    @Column(name = "codigo_municipio", length = 7)
    private String codigoMunicipio;

    @Column(length = 2)
    private String uf;

    public String emUmaLinha() {
        var texto = new StringBuilder();
        juntar(texto, "", logradouro);
        juntar(texto, ", ", numero);
        juntar(texto, " - ", complemento);
        juntar(texto, " - ", bairro);
        juntar(texto, " - ", municipio);
        juntar(texto, "/", uf);
        juntar(texto, " - CEP ", cep == null ? null : cep.replaceFirst("(\\d{5})(\\d{3})", "$1-$2"));
        return texto.toString();
    }

    private static void juntar(StringBuilder texto, String separador, String parte) {
        if (parte == null) return;
        if (!texto.isEmpty()) texto.append(separador);
        texto.append(parte);
    }
}
