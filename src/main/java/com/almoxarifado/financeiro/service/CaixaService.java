package com.almoxarifado.financeiro.service;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.financeiro.dto.CaixaResponse;
import com.almoxarifado.financeiro.entity.*;
import com.almoxarifado.financeiro.repository.CaixaMovimentoRepository;
import com.almoxarifado.financeiro.repository.CaixaRepository;
import com.almoxarifado.shared.documento.Texto;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import com.almoxarifado.venda.entity.FormaPagamento;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Caixa do balcão. Tudo o que entra ou sai pelo balcão passa por ele: venda à vista, parcela recebida,
 * devolução, suprimento, sangria e conta paga em dinheiro. No fechamento, o dinheiro contado
 * é comparado com o que devia estar na gaveta.
 */
@Service
@RequiredArgsConstructor
public class CaixaService {

    private final CaixaRepository caixaRepository;
    private final CaixaMovimentoRepository movimentoRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public Optional<CaixaResponse> atual() {
        return caixaRepository.aberto().map(this::resumo);
    }

    @Transactional(readOnly = true)
    public CaixaResponse buscar(Long id) {
        return resumo(caixaRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Caixa", id)));
    }

    @Transactional(readOnly = true)
    public Page<CaixaResponse> fechados(Pageable pageable) {
        return caixaRepository.fechados(pageable).map(c -> CaixaResponse.from(c, java.util.List.of(), java.util.Map.of()));
    }

    @Transactional
    public CaixaResponse abrir(BigDecimal valorInicial) {
        caixaRepository.aberto().ifPresent(c -> {
            throw new BusinessException("O caixa já está aberto desde " + CaixaResponse.formatar(c.getAbertoEm()) + ".");
        });
        Caixa caixa = new Caixa();
        caixa.setValorInicial(dinheiro(valorInicial));
        caixa.setAbertoPor(usuarioLogado());
        caixaRepository.saveAndFlush(caixa);
        return resumo(caixa);
    }

    @Transactional
    public CaixaResponse suprimento(BigDecimal valor, String descricao) {
        Caixa caixa = exigirAberto("Abra o caixa antes do suprimento.");
        lancarNo(caixa, TipoMovimentoCaixa.SUPRIMENTO, MeioPagamento.DINHEIRO, dinheiro(valor),
                Texto.vazioParaNulo(descricao) != null ? descricao.trim() : "Suprimento", null, null, usuarioLogado());
        return resumo(caixa);
    }

    /** Dinheiro que sai da gaveta: não sai mais do que tem. */
    @Transactional
    public CaixaResponse sangria(BigDecimal valor, String descricao) {
        Caixa caixa = exigirAberto("Abra o caixa antes da sangria.");
        BigDecimal naGaveta = dinheiroNaGaveta(caixa);
        if (dinheiro(valor).compareTo(naGaveta) > 0) {
            throw new BusinessException("Na gaveta só deve ter " + CaixaResponse.moeda(naGaveta) + " em dinheiro.");
        }
        lancarNo(caixa, TipoMovimentoCaixa.SANGRIA, MeioPagamento.DINHEIRO, dinheiro(valor).negate(),
                Texto.vazioParaNulo(descricao) != null ? descricao.trim() : "Sangria", null, null, usuarioLogado());
        return resumo(caixa);
    }

    @Transactional
    public CaixaResponse fechar(BigDecimal valorContado, String observacao) {
        Caixa caixa = exigirAberto("Não há caixa aberto.");
        caixa.setValorEsperado(dinheiroNaGaveta(caixa));
        caixa.setValorContado(dinheiro(valorContado));
        caixa.setObservacao(Texto.vazioParaNulo(observacao));
        caixa.setStatus(StatusCaixa.FECHADO);
        caixa.setFechadoPor(usuarioLogado());
        caixa.setFechadoEm(LocalDateTime.now());
        caixaRepository.saveAndFlush(caixa);
        return resumo(caixa);
    }

    // ---- para vendas e contas ----

    /** Trava o caixa aberto, ou recusa com a mensagem dada. */
    public Caixa exigirAberto(String mensagem) {
        return caixaRepository.abertoComLock().orElseThrow(() -> new BusinessException(mensagem));
    }

    public boolean aberto() {
        return caixaRepository.aberto().isPresent();
    }

    /**
     * Lança no caixa aberto. Sem caixa aberto: recusa, ou, quando quem lança é o processo de fundo da NF-e,
     * registra fora de caixa para não perder o dinheiro.
     */
    public CaixaMovimento lancar(TipoMovimentoCaixa tipo, MeioPagamento meio, BigDecimal valor, String descricao,
                                 Long vendaId, Long tituloId, Usuario usuario, String seFechado) {
        Caixa caixa = seFechado == null
                ? caixaRepository.abertoComLock().orElse(null)
                : exigirAberto(seFechado);
        return lancarNo(caixa, tipo, meio, valor, descricao, vendaId, tituloId, usuario);
    }

    public static MeioPagamento meio(FormaPagamento forma) {
        return switch (forma) {
            case DINHEIRO -> MeioPagamento.DINHEIRO;
            case PIX -> MeioPagamento.PIX;
            case DEBITO -> MeioPagamento.DEBITO;
            case CREDITO -> MeioPagamento.CREDITO;
            case PRAZO -> throw new IllegalArgumentException("Venda a prazo não passa pelo caixa na venda.");
        };
    }

    // ---- apoio ----

    private CaixaMovimento lancarNo(Caixa caixa, TipoMovimentoCaixa tipo, MeioPagamento meio, BigDecimal valor,
                                    String descricao, Long vendaId, Long tituloId, Usuario usuario) {
        CaixaMovimento m = new CaixaMovimento();
        m.setCaixaId(caixa == null ? null : caixa.getId());
        m.setTipo(tipo);
        m.setMeio(meio);
        m.setValor(valor.setScale(2, RoundingMode.HALF_UP));
        m.setDescricao(descricao.length() > 200 ? descricao.substring(0, 200) : descricao);
        m.setVendaId(vendaId);
        m.setTituloId(tituloId);
        m.setUsuario(usuario);
        return movimentoRepository.save(m);
    }

    private BigDecimal dinheiroNaGaveta(Caixa caixa) {
        movimentoRepository.flush();
        return caixa.getValorInicial().add(movimentoRepository.somaPorMeio(caixa.getId(), MeioPagamento.DINHEIRO));
    }

    private CaixaResponse resumo(Caixa caixa) {
        movimentoRepository.flush();
        var movimentos = movimentoRepository.findByCaixaIdOrderByIdDesc(caixa.getId());
        var porMeio = new java.util.EnumMap<MeioPagamento, BigDecimal>(MeioPagamento.class);
        for (var m : movimentos) {
            porMeio.merge(m.getMeio(), m.getValor(), BigDecimal::add);
        }
        return CaixaResponse.from(caixa, movimentos, porMeio);
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        if (valor == null || valor.signum() < 0) {
            throw new BusinessException("Informe um valor de zero para cima.");
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private Usuario usuarioLogado() {
        var email = SecurityContextHolder.getContext().getAuthentication().getName();
        return usuarioRepository.findByEmail(email).orElseThrow();
    }
}
