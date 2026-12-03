package com.almoxarifado.empresa.service;

import com.almoxarifado.empresa.dto.EmpresaRequest;
import com.almoxarifado.empresa.dto.EmpresaResponse;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.repository.EmpresaRepository;
import com.almoxarifado.shared.endereco.EnderecoDto;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmpresaService {

    private final EmpresaRepository empresaRepository;

    @Transactional(readOnly = true)
    public EmpresaResponse buscar() {
        return empresaRepository.findById(Empresa.ID)
                .map(EmpresaResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa ainda não cadastrada."));
    }

    /** Emitente para os documentos; sem ele nada pode ser emitido. */
    @Transactional(readOnly = true)
    public Empresa emitente() {
        return empresaRepository.findById(Empresa.ID)
                .orElseThrow(() -> new BusinessException("Cadastre os dados da empresa antes de emitir documentos."));
    }

    @Transactional
    public EmpresaResponse salvar(EmpresaRequest request) {
        var empresa = empresaRepository.findById(Empresa.ID).orElseGet(Empresa::new);
        empresa.setRazaoSocial(request.razaoSocial());
        empresa.setNomeFantasia(request.nomeFantasia());
        empresa.setCnpj(request.cnpj());
        empresa.setInscricaoEstadual(request.inscricaoEstadual());
        empresa.setRegime(request.regime());
        empresa.setDataInicioAtividade(request.dataInicioAtividade());
        empresa.setTelefone(request.telefone());
        empresa.setEmail(request.email());
        empresa.setEndereco(EnderecoDto.paraEntidade(request.endereco()));
        return EmpresaResponse.from(empresaRepository.save(empresa));
    }
}
