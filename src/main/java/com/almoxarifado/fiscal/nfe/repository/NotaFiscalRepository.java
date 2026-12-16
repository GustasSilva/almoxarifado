package com.almoxarifado.fiscal.nfe.repository;

import com.almoxarifado.fiscal.nfe.dto.NotaFiscalResumo;
import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.fiscal.nfe.entity.NotaFiscal;
import com.almoxarifado.fiscal.nfe.entity.StatusNotaFiscal;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotaFiscalRepository extends JpaRepository<NotaFiscal, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT n FROM NotaFiscal n WHERE n.id = :id")
    Optional<NotaFiscal> findByIdComLock(Long id);

    Optional<NotaFiscal> findByReferencia(String referencia);

    boolean existsByVendaIdAndStatus(Long vendaId, StatusNotaFiscal status);

    long countByVendaId(Long vendaId);

    @Query("SELECT COALESCE(MAX(n.numero), 0) FROM NotaFiscal n WHERE n.ambiente = :ambiente")
    int ultimoNumero(AmbienteFiscal ambiente);

    /** Já enviadas, ainda sem resposta, com a consulta vencida. */
    @Query("""
            SELECT n.id FROM NotaFiscal n
            WHERE n.status = com.almoxarifado.fiscal.nfe.entity.StatusNotaFiscal.PROCESSANDO
              AND n.enviadaEm IS NOT NULL AND n.proximaConsulta <= :agora
            ORDER BY n.proximaConsulta
            """)
    List<Long> paraConsultar(LocalDateTime agora, Pageable limite);

    /** Autorizadas (ou já canceladas) com XML, DANFE ou e-mail pendente. */
    @Query("""
            SELECT n.id FROM NotaFiscal n
            WHERE n.status <> com.almoxarifado.fiscal.nfe.entity.StatusNotaFiscal.PROCESSANDO
              AND n.proximaConsulta IS NOT NULL AND n.proximaConsulta <= :agora
            ORDER BY n.proximaConsulta
            """)
    List<Long> paraCompletar(LocalDateTime agora, Pageable limite);

    @Query(value = """
            SELECT new com.almoxarifado.fiscal.nfe.dto.NotaFiscalResumo(
                n.id, n.vendaId, v.numero, n.finalidade, n.status, n.ambiente, n.numero, n.serie, n.chave,
                n.destinatario, n.valorTotal, n.mensagem, n.criadoEm, n.autorizadaEm)
            FROM NotaFiscal n, com.almoxarifado.venda.entity.Venda v
            WHERE v.id = n.vendaId AND (:vendaId IS NULL OR n.vendaId = :vendaId)
            ORDER BY n.id DESC
            """,
            countQuery = "SELECT COUNT(n) FROM NotaFiscal n WHERE (:vendaId IS NULL OR n.vendaId = :vendaId)")
    Page<NotaFiscalResumo> listar(Long vendaId, Pageable pageable);
}
