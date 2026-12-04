package com.almoxarifado.entrada.repository;

import com.almoxarifado.entrada.dto.NotaEntradaResumo;
import com.almoxarifado.entrada.entity.NotaEntrada;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

public interface NotaEntradaRepository extends JpaRepository<NotaEntrada, Long> {

    Optional<NotaEntrada> findByChave(String chave);

    /** Lista sem carregar o XML de cada nota. */
    @Query(value = """
            SELECT new com.almoxarifado.entrada.dto.NotaEntradaResumo(
                n.id, n.chave, n.numero, n.serie, n.dataEmissao, f.id, f.razaoSocial, f.cnpj,
                n.valorTotal, n.status,
                (SELECT COUNT(i) FROM NotaEntradaItem i WHERE i.nota = n), n.criadoEm)
            FROM NotaEntrada n JOIN n.fornecedor f
            ORDER BY n.criadoEm DESC, n.id DESC
            """,
            countQuery = "SELECT COUNT(n) FROM NotaEntrada n")
    Page<NotaEntradaResumo> listar(Pageable pageable);

    /** Trava a nota: dois cliques em "lançar" não podem dar entrada duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT n FROM NotaEntrada n WHERE n.id = :id")
    Optional<NotaEntrada> findByIdComLock(Long id);

    long countByDataEmissaoBetween(LocalDate inicio, LocalDate fim);

    @Query("SELECT COALESCE(SUM(n.valorTotal), 0) FROM NotaEntrada n WHERE n.dataEmissao BETWEEN :inicio AND :fim")
    BigDecimal somaNoPeriodo(LocalDate inicio, LocalDate fim);

    @Query("SELECT n.xml FROM NotaEntrada n WHERE n.id = :id")
    Optional<String> buscarXml(Long id);
}
