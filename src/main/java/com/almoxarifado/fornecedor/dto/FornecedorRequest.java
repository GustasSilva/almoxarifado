package com.almoxarifado.fornecedor.dto;

import com.almoxarifado.shared.documento.Cnpj;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.endereco.EnderecoDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FornecedorRequest(
        @NotBlank(message = "Razão social obrigatória")
        @Size(max = 150, message = "Razão social deve ter no máximo 150 caracteres")
        String razaoSocial,

        @Cnpj
        String cnpj,

        @Size(max = 14, message = "Inscrição estadual deve ter no máximo 14 caracteres")
        String inscricaoEstadual,

        @Size(max = 100)
        String contato,

        @Size(max = 20)
        String telefone,

        @Email(message = "E-mail inválido")
        @Size(max = 150)
        String email,

        @Valid
        EnderecoDto endereco
) {
    public FornecedorRequest {
        cnpj = Documento.normalizar(cnpj);
        inscricaoEstadual = Documento.normalizar(inscricaoEstadual);
        contato = Texto.vazioParaNulo(contato);
        telefone = Texto.vazioParaNulo(telefone);
        email = Texto.vazioParaNulo(email);
    }
}
