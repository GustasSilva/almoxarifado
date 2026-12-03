package com.almoxarifado.shared.endereco;

import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.documento.Texto;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EnderecoDto(
        @Pattern(regexp = "\\d{8}", message = "CEP deve ter 8 dígitos")
        String cep,

        @Size(max = 60, message = "Logradouro deve ter no máximo 60 caracteres")
        String logradouro,

        @Size(max = 10, message = "Número deve ter no máximo 10 caracteres")
        String numero,

        @Size(max = 60, message = "Complemento deve ter no máximo 60 caracteres")
        String complemento,

        @Size(max = 60, message = "Bairro deve ter no máximo 60 caracteres")
        String bairro,

        @Size(max = 60, message = "Município deve ter no máximo 60 caracteres")
        String municipio,

        @Pattern(regexp = "\\d{7}", message = "Código IBGE do município deve ter 7 dígitos")
        String codigoMunicipio,

        @Pattern(regexp = "AC|AL|AM|AP|BA|CE|DF|ES|GO|MA|MG|MS|MT|PA|PB|PE|PI|PR|RJ|RN|RO|RR|RS|SC|SE|SP|TO",
                message = "UF inválida")
        String uf
) {
    public EnderecoDto {
        cep = Documento.normalizar(cep);
        logradouro = Texto.vazioParaNulo(logradouro);
        numero = Texto.vazioParaNulo(numero);
        complemento = Texto.vazioParaNulo(complemento);
        bairro = Texto.vazioParaNulo(bairro);
        municipio = Texto.vazioParaNulo(municipio);
        codigoMunicipio = Documento.normalizar(codigoMunicipio);
        uf = Documento.normalizar(uf);
    }

    public static EnderecoDto from(Endereco e) {
        if (e == null) return null;
        return new EnderecoDto(e.getCep(), e.getLogradouro(), e.getNumero(), e.getComplemento(),
                e.getBairro(), e.getMunicipio(), e.getCodigoMunicipio(), e.getUf());
    }

    public static Endereco paraEntidade(EnderecoDto dto) {
        if (dto == null) return null;
        return new Endereco(dto.cep, dto.logradouro, dto.numero, dto.complemento,
                dto.bairro, dto.municipio, dto.codigoMunicipio, dto.uf);
    }
}
