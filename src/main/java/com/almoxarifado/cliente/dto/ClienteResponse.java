package com.almoxarifado.cliente.dto;

import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.entity.IndicadorIe;
import com.almoxarifado.shared.endereco.EnderecoDto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ClienteResponse(
        Long id,
        String nome,
        String cpfCnpj,
        String inscricaoEstadual,
        IndicadorIe indicadorIe,
        String contato,
        String telefone,
        String email,
        Integer prazoDias,
        BigDecimal limiteCredito,
        EnderecoDto endereco,
        Boolean ativo,
        LocalDateTime criadoEm
) {
    public static ClienteResponse from(Cliente c) {
        return new ClienteResponse(c.getId(), c.getNome(), c.getCpfCnpj(), c.getInscricaoEstadual(),
                c.getIndicadorIe(), c.getContato(), c.getTelefone(), c.getEmail(),
                c.getPrazoDias(), c.getLimiteCredito(), EnderecoDto.from(c.getEndereco()),
                c.getAtivo(), c.getCriadoEm());
    }
}
