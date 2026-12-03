package com.almoxarifado.cliente.repository;

import com.almoxarifado.cliente.entity.Cliente;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    boolean existsByCpfCnpj(String cpfCnpj);

    @Query("""
            SELECT c FROM Cliente c
            WHERE LOWER(c.nome) LIKE LOWER(CONCAT('%', :nome, '%'))
               OR (:documento <> '' AND c.cpfCnpj LIKE CONCAT(:documento, '%'))
            """)
    Page<Cliente> buscar(String nome, String documento, Pageable pageable);
}
