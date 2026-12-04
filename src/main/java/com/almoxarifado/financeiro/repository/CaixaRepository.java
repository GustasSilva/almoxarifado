package com.almoxarifado.financeiro.repository;

import com.almoxarifado.financeiro.entity.Caixa;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface CaixaRepository extends JpaRepository<Caixa, Long> {

    @Query("SELECT c FROM Caixa c WHERE c.status = com.almoxarifado.financeiro.entity.StatusCaixa.ABERTO")
    Optional<Caixa> aberto();

    /** Trava o caixa aberto: lançar e fechar ao mesmo tempo não se cruzam. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Caixa c WHERE c.status = com.almoxarifado.financeiro.entity.StatusCaixa.ABERTO")
    Optional<Caixa> abertoComLock();

    @Query("SELECT c FROM Caixa c WHERE c.status = com.almoxarifado.financeiro.entity.StatusCaixa.FECHADO ORDER BY c.id DESC")
    Page<Caixa> fechados(Pageable pageable);
}
