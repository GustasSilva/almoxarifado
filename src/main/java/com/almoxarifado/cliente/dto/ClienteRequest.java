package com.almoxarifado.cliente.dto;

import com.almoxarifado.cliente.entity.IndicadorIe;
import com.almoxarifado.shared.documento.CpfOuCnpj;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.endereco.EnderecoDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ClienteRequest(
        @NotBlank(message = "Nome obrigatório")
        @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
        String nome,

        @CpfOuCnpj
        String cpfCnpj,

        @Size(max = 14, message = "Inscrição estadual deve ter no máximo 14 caracteres")
        String inscricaoEstadual,

        IndicadorIe indicadorIe,

        @Size(max = 100, message = "Contato deve ter no máximo 100 caracteres")
        String contato,

        @Size(max = 20, message = "Telefone deve ter no máximo 20 caracteres")
        String telefone,

        @Email(message = "E-mail inválido")
        @Size(max = 150, message = "E-mail deve ter no máximo 150 caracteres")
        String email,

        @Min(value = 0, message = "Prazo não pode ser negativo")
        @Max(value = 365, message = "Prazo deve ter no máximo 365 dias")
        Integer prazoDias,

        @DecimalMin(value = "0", message = "Limite de crédito não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "Limite de crédito deve ter no máximo 2 casas decimais")
        BigDecimal limiteCredito,

        @Valid
        EnderecoDto endereco
) {
    public ClienteRequest {
        cpfCnpj = Documento.normalizar(cpfCnpj);
        inscricaoEstadual = Documento.normalizar(inscricaoEstadual);
        indicadorIe = indicadorIe != null ? indicadorIe : IndicadorIe.NAO_CONTRIBUINTE;
        contato = Texto.vazioParaNulo(contato);
        telefone = Texto.vazioParaNulo(telefone);
        email = Texto.vazioParaNulo(email);
        prazoDias = prazoDias != null ? prazoDias : 0;
        limiteCredito = limiteCredito != null ? limiteCredito : BigDecimal.ZERO;
    }
}
