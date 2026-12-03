package com.almoxarifado.empresa.dto;

import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.shared.documento.Cnpj;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.endereco.EnderecoDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

public record EmpresaRequest(
        @NotBlank(message = "Razão social obrigatória")
        @Size(max = 150, message = "Razão social deve ter no máximo 150 caracteres")
        String razaoSocial,

        @Size(max = 150, message = "Nome fantasia deve ter no máximo 150 caracteres")
        String nomeFantasia,

        @NotNull(message = "CNPJ obrigatório")
        @Cnpj
        String cnpj,

        @Size(max = 14, message = "Inscrição estadual deve ter no máximo 14 caracteres")
        String inscricaoEstadual,

        @NotNull(message = "Regime tributário obrigatório")
        RegimeTributario regime,

        @NotNull(message = "Data de início de atividade obrigatória")
        LocalDate dataInicioAtividade,

        @Size(max = 20, message = "Telefone deve ter no máximo 20 caracteres")
        String telefone,

        @Email(message = "E-mail inválido")
        @Size(max = 150, message = "E-mail deve ter no máximo 150 caracteres")
        String email,

        @Valid
        EnderecoDto endereco
) {
    public EmpresaRequest {
        nomeFantasia = Texto.vazioParaNulo(nomeFantasia);
        cnpj = Documento.normalizar(cnpj);
        inscricaoEstadual = Documento.normalizar(inscricaoEstadual);
        telefone = Texto.vazioParaNulo(telefone);
        email = Texto.vazioParaNulo(email);
    }
}
