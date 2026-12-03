package com.almoxarifado.romaneio.repository;

import com.almoxarifado.romaneio.entity.Romaneio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RomaneioRepository extends JpaRepository<Romaneio, Long> {

    @Query(value = "SELECT nextval('romaneio_numero_seq')", nativeQuery = true)
    long nextNumero();

    Page<Romaneio> findAllByOrderByCriadoEmDesc(Pageable pageable);
}
