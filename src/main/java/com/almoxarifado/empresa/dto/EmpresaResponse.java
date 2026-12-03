package com.almoxarifado.empresa.dto;

import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.shared.endereco.EnderecoDto;

import java.time.LocalDate;

public record EmpresaResponse(
        String razaoSocial,
        String nomeFantasia,
        String cnpj,
        String inscricaoEstadual,
        RegimeTributario regime,
        int crt,
        LocalDate dataInicioAtividade,
        String telefone,
        String email,
        EnderecoDto endereco
) {
    public static EmpresaResponse from(Empresa e) {
        return new EmpresaResponse(e.getRazaoSocial(), e.getNomeFantasia(), e.getCnpj(), e.getInscricaoEstadual(),
                e.getRegime(), e.getRegime().getCrt(), e.getDataInicioAtividade(),
                e.getTelefone(), e.getEmail(), EnderecoDto.from(e.getEndereco()));
    }
}
