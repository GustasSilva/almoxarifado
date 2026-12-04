package com.almoxarifado.mei.repository;

import com.almoxarifado.mei.entity.LimiteMei;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LimiteMeiRepository extends JpaRepository<LimiteMei, Integer> {

    /** O do próprio ano ou, sem ele, o mais recente antes. */
    Optional<LimiteMei> findFirstByAnoLessThanEqualOrderByAnoDesc(Integer ano);

    Optional<LimiteMei> findFirstByOrderByAnoAsc();
}
