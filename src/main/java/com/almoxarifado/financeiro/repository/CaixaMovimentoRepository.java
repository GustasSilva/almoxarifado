package com.almoxarifado.financeiro.repository;

import com.almoxarifado.financeiro.entity.CaixaMovimento;
import com.almoxarifado.financeiro.entity.MeioPagamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;

public interface CaixaMovimentoRepository extends JpaRepository<CaixaMovimento, Long> {

    List<CaixaMovimento> findByCaixaIdOrderByIdDesc(Long caixaId);

    List<CaixaMovimento> findByVendaIdOrderById(Long vendaId);

    @Query("SELECT COALESCE(SUM(m.valor), 0) FROM CaixaMovimento m WHERE m.caixaId = :caixaId AND m.meio = :meio")
    BigDecimal somaPorMeio(Long caixaId, MeioPagamento meio);
}
