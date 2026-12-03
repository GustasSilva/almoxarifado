package com.almoxarifado.fornecedor.dto;

import com.almoxarifado.fornecedor.entity.Fornecedor;
import com.almoxarifado.shared.endereco.EnderecoDto;

import java.time.LocalDateTime;

public record FornecedorResponse(
        Long id,
        String razaoSocial,
        String cnpj,
        String inscricaoEstadual,
        String contato,
        String telefone,
        String email,
        EnderecoDto endereco,
        Boolean ativo,
        LocalDateTime criadoEm
) {
    public static FornecedorResponse from(Fornecedor f) {
        return new FornecedorResponse(
                f.getId(), f.getRazaoSocial(), f.getCnpj(), f.getInscricaoEstadual(),
                f.getContato(), f.getTelefone(), f.getEmail(),
                EnderecoDto.from(f.getEndereco()),
                f.getAtivo(), f.getCriadoEm()
        );
    }
}
