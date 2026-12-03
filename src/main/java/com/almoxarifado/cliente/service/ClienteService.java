package com.almoxarifado.cliente.service;

import com.almoxarifado.cliente.dto.ClienteRequest;
import com.almoxarifado.cliente.dto.ClienteResponse;
import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.entity.IndicadorIe;
import com.almoxarifado.cliente.repository.ClienteRepository;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.endereco.EnderecoDto;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClienteService {

    private final ClienteRepository clienteRepository;

    /** Busca por parte do nome ou pelo começo do CPF/CNPJ, com ou sem pontuação. */
    @Transactional(readOnly = true)
    public Page<ClienteResponse> listar(String busca, Pageable pageable) {
        String documento = Documento.normalizar(busca);
        boolean pareceDocumento = documento != null && documento.matches("[0-9].*");
        return clienteRepository.buscar(busca.trim(), pareceDocumento ? documento : "", pageable)
                .map(ClienteResponse::from);
    }

    @Transactional(readOnly = true)
    public ClienteResponse buscarPorId(Long id) {
        return ClienteResponse.from(buscarEntidade(id));
    }

    @Transactional
    public ClienteResponse criar(ClienteRequest request) {
        return salvar(new Cliente(), request);
    }

    @Transactional
    public ClienteResponse atualizar(Long id, ClienteRequest request) {
        return salvar(buscarEntidade(id), request);
    }

    @Transactional
    public void alterarAtivo(Long id, boolean ativo) {
        buscarEntidade(id).setAtivo(ativo);
    }

    private ClienteResponse salvar(Cliente cliente, ClienteRequest request) {
        validarInscricaoEstadual(request);
        if (request.cpfCnpj() != null
                && !request.cpfCnpj().equals(cliente.getCpfCnpj())
                && clienteRepository.existsByCpfCnpj(request.cpfCnpj())) {
            throw new BusinessException("Já existe um cliente com o documento: " + Documento.formatar(request.cpfCnpj()));
        }
        cliente.setNome(request.nome());
        cliente.setCpfCnpj(request.cpfCnpj());
        cliente.setInscricaoEstadual(request.inscricaoEstadual());
        cliente.setIndicadorIe(request.indicadorIe());
        cliente.setContato(request.contato());
        cliente.setTelefone(request.telefone());
        cliente.setEmail(request.email());
        cliente.setPrazoDias(request.prazoDias());
        cliente.setLimiteCredito(request.limiteCredito());
        cliente.setEndereco(EnderecoDto.paraEntidade(request.endereco()));
        return ClienteResponse.from(clienteRepository.save(cliente));
    }

    private void validarInscricaoEstadual(ClienteRequest request) {
        boolean temInscricao = request.inscricaoEstadual() != null;
        if (request.indicadorIe() == IndicadorIe.CONTRIBUINTE && !temInscricao) {
            throw new BusinessException("Cliente contribuinte de ICMS precisa de inscrição estadual.");
        }
        if (request.indicadorIe() == IndicadorIe.ISENTO && temInscricao) {
            throw new BusinessException("Cliente isento não deve ter inscrição estadual.");
        }
    }

    private Cliente buscarEntidade(Long id) {
        return clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente", id));
    }
}
