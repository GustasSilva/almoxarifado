package com.almoxarifado.entrada.repository;

import com.almoxarifado.entrada.entity.ProdutoFornecedor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProdutoFornecedorRepository extends JpaRepository<ProdutoFornecedor, Long> {

    Optional<ProdutoFornecedor> findByFornecedor_IdAndCodigoFornecedorAndUnidade(
            Long fornecedorId, String codigoFornecedor, String unidade);
}
