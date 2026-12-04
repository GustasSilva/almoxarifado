package com.almoxarifado.financeiro.repository;

import com.almoxarifado.financeiro.entity.Titulo;
import com.almoxarifado.financeiro.entity.TipoTitulo;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TituloRepository extends JpaRepository<Titulo, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Titulo t WHERE t.id = :id")
    Optional<Titulo> findByIdComLock(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Titulo t WHERE t.vendaId = :vendaId ORDER BY t.parcela")
    List<Titulo> daVendaComLock(Long vendaId);

    List<Titulo> findByVendaIdOrderByParcela(Long vendaId);

    List<Titulo> findByNotaEntradaIdOrderByParcela(Long notaEntradaId);

    /**
     * situacao: ABERTOS, VENCIDOS, PAGOS, CANCELADOS ou nulo (todos).
     * Busca no texto da descrição, do documento e no nome do cliente ou fornecedor.
     */
    @Query("""
            SELECT t FROM Titulo t LEFT JOIN t.cliente c LEFT JOIN t.fornecedor f
            WHERE t.tipo = :tipo
              AND (:situacao IS NULL
                   OR (:situacao = 'ABERTOS' AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.ABERTO)
                   OR (:situacao = 'VENCIDOS' AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.ABERTO
                       AND t.vencimento < :hoje)
                   OR (:situacao = 'PAGOS' AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.PAGO)
                   OR (:situacao = 'CANCELADOS' AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.CANCELADO))
              AND (:busca IS NULL OR LOWER(t.descricao) LIKE :busca OR LOWER(COALESCE(t.documento, '')) LIKE :busca
                   OR LOWER(COALESCE(c.nome, '')) LIKE :busca OR LOWER(COALESCE(f.razaoSocial, '')) LIKE :busca)
            """)
    Page<Titulo> listar(TipoTitulo tipo, String situacao, String busca, LocalDate hoje, Pageable pageable);

    @Query("""
            SELECT COALESCE(SUM(t.valor - t.valorBaixado), 0) FROM Titulo t
            WHERE t.tipo = :tipo AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.ABERTO
            """)
    BigDecimal emAberto(TipoTitulo tipo);

    /** Em aberto com vencimento antes da data. */
    @Query("""
            SELECT COALESCE(SUM(t.valor - t.valorBaixado), 0) FROM Titulo t
            WHERE t.tipo = :tipo AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.ABERTO
              AND t.vencimento < :ate
            """)
    BigDecimal emAbertoAntes(TipoTitulo tipo, LocalDate ate);

    @Query("""
            SELECT COALESCE(SUM(t.valor - t.valorBaixado), 0) FROM Titulo t
            WHERE t.tipo = com.almoxarifado.financeiro.entity.TipoTitulo.RECEBER
              AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.ABERTO AND t.cliente.id = :clienteId
            """)
    BigDecimal emAbertoDoCliente(Long clienteId);

    /** A parcela vencida mais antiga do cliente, se houver. */
    @Query("""
            SELECT MIN(t.vencimento) FROM Titulo t
            WHERE t.tipo = com.almoxarifado.financeiro.entity.TipoTitulo.RECEBER
              AND t.status = com.almoxarifado.financeiro.entity.StatusTitulo.ABERTO
              AND t.cliente.id = :clienteId AND t.vencimento < :hoje
            """)
    LocalDate vencidoMaisAntigo(Long clienteId, LocalDate hoje);
}
