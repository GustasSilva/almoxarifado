package com.almoxarifado.fiscal.repository;

import com.almoxarifado.empresa.entity.RegimeTributario;
import com.almoxarifado.fiscal.entity.Destino;
import com.almoxarifado.fiscal.entity.ModeloDocumento;
import com.almoxarifado.fiscal.entity.OperacaoFiscal;
import com.almoxarifado.fiscal.entity.RegraFiscal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RegraFiscalRepository extends JpaRepository<RegraFiscal, Long> {

    /** A regra específica para ST vem antes da que vale para qualquer item. */
    @Query("""
            SELECT r FROM RegraFiscal r
            WHERE r.regime = :regime AND r.operacao = :operacao
              AND r.destino = :destino AND r.modelo = :modelo
              AND (r.sujeitoSt IS NULL OR r.sujeitoSt = :sujeitoSt)
            ORDER BY CASE WHEN r.sujeitoSt IS NULL THEN 1 ELSE 0 END
            """)
    List<RegraFiscal> buscar(RegimeTributario regime, OperacaoFiscal operacao, Destino destino,
                             ModeloDocumento modelo, boolean sujeitoSt);

    List<RegraFiscal> findByRegimeOrderByOperacaoAscModeloAscDestinoAsc(RegimeTributario regime);
}
