package com.almoxarifado.fiscal.nfe.repository;

import com.almoxarifado.fiscal.nfe.entity.FiscalOutbox;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface FiscalOutboxRepository extends JpaRepository<FiscalOutbox, Long> {

    @Query("SELECT o.id FROM FiscalOutbox o WHERE o.processadoEm IS NULL AND o.proximaTentativa <= :agora ORDER BY o.id")
    List<Long> pendentes(LocalDateTime agora, Pageable limite);
}
