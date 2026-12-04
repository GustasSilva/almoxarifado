package com.almoxarifado.venda.repository;

import com.almoxarifado.venda.dto.VendaResumo;
import com.almoxarifado.venda.entity.StatusVenda;
import com.almoxarifado.venda.entity.Venda;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface VendaRepository extends JpaRepository<Venda, Long> {

    @Query(value = "SELECT nextval('venda_numero_seq')", nativeQuery = true)
    long proximoNumero();

    /** Trava a venda: duas mudanças de situação ao mesmo tempo não podem baixar ou reservar em dobro. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Venda v WHERE v.id = :id")
    Optional<Venda> findByIdComLock(Long id);

    Optional<Venda> findByChaveNota(String chaveNota);

    @Query(value = """
            SELECT new com.almoxarifado.venda.dto.VendaResumo(
                v.id, v.numero, v.status, v.balcao, c.nome, v.formaPagamento, v.total,
                (SELECT COUNT(i) FROM VendaItem i WHERE i.venda = v), v.criadoEm, v.faturadoEm)
            FROM Venda v LEFT JOIN v.cliente c
            WHERE (:status IS NULL OR v.status = :status)
            ORDER BY v.numero DESC
            """,
            countQuery = "SELECT COUNT(v) FROM Venda v WHERE (:status IS NULL OR v.status = :status)")
    Page<VendaResumo> listar(StatusVenda status, Pageable pageable);
}
