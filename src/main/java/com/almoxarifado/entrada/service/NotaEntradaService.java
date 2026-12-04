package com.almoxarifado.entrada.service;

import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.empresa.service.EmpresaService;
import com.almoxarifado.financeiro.service.TituloService;
import com.almoxarifado.entrada.dto.ComprasDoAnoResponse;
import com.almoxarifado.entrada.dto.LancamentoRequest;
import com.almoxarifado.entrada.dto.NotaEntradaResponse;
import com.almoxarifado.entrada.dto.NotaEntradaResumo;
import com.almoxarifado.entrada.entity.NotaEntrada;
import com.almoxarifado.entrada.entity.NotaEntradaItem;
import com.almoxarifado.entrada.entity.ProdutoFornecedor;
import com.almoxarifado.entrada.entity.StatusNotaEntrada;
import com.almoxarifado.entrada.repository.NotaEntradaRepository;
import com.almoxarifado.entrada.repository.ProdutoFornecedorRepository;
import com.almoxarifado.entrada.xml.LeitorNfe;
import com.almoxarifado.entrada.xml.NfeLida;
import com.almoxarifado.fornecedor.entity.Fornecedor;
import com.almoxarifado.fornecedor.repository.FornecedorRepository;
import com.almoxarifado.movimentacao.dto.MovimentacaoRequest;
import com.almoxarifado.movimentacao.entity.MotivoMovimentacao;
import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.movimentacao.service.MovimentacaoService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Entrada de mercadorias pelo XML da NF-e: importa (sem mexer no estoque), a conferência liga cada item
 * a um produto e o lançamento dá entrada pelas movimentações.
 */
@Service
@RequiredArgsConstructor
public class NotaEntradaService {

    private final NotaEntradaRepository notaRepository;
    private final ProdutoFornecedorRepository deParaRepository;
    private final FornecedorRepository fornecedorRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EmpresaService empresaService;
    private final MovimentacaoService movimentacaoService;
    private final TituloService tituloService;

    @Transactional
    public NotaEntradaResponse importar(byte[] arquivo) {
        if (arquivo == null || arquivo.length == 0) {
            throw new BusinessException("Envie o arquivo XML da nota.");
        }
        NfeLida lida = LeitorNfe.ler(arquivo);

        var cnpjLoja = empresaService.emitente().getCnpj();
        if (!cnpjLoja.equals(lida.cnpjDestinatario())) {
            throw new BusinessException("Esta nota não é para a loja: o destinatário é %s."
                    .formatted(lida.cnpjDestinatario() == null ? "um CPF" : Documento.formatar(lida.cnpjDestinatario())));
        }
        notaRepository.findByChave(lida.chave()).ifPresent(n -> {
            throw new BusinessException("Esta nota já foi importada: NF-e %d de %s."
                    .formatted(n.getNumero(), n.getFornecedor().getRazaoSocial()));
        });

        var fornecedor = fornecedorRepository.findByCnpj(lida.emitente().cnpj())
                .orElseGet(() -> cadastrarFornecedor(lida.emitente()));

        var nota = new NotaEntrada();
        nota.setChave(lida.chave());
        nota.setNumero(lida.numero());
        nota.setSerie(lida.serie());
        nota.setDataEmissao(lida.dataEmissao());
        nota.setFornecedor(fornecedor);
        nota.setValorProdutos(lida.valorProdutos());
        nota.setValorTotal(lida.valorTotal());
        nota.setXml(comoTexto(arquivo));
        nota.setImportadaPor(usuarioLogado());
        for (var lido : lida.itens()) {
            var item = new NotaEntradaItem();
            item.setNumeroItem(lido.numero());
            item.setCodigoFornecedor(lido.codigo());
            item.setDescricao(lido.descricao());
            item.setNcm(lido.ncm());
            item.setCest(lido.cest());
            item.setGtin(lido.gtin());
            item.setCfop(lido.cfop());
            item.setOrigem(lido.origem());
            item.setUnidade(lido.unidade());
            item.setQuantidade(lido.quantidade());
            item.setValorUnitario(lido.valorUnitario());
            item.setValorProdutos(lido.valorProdutos());
            item.setCustoTotal(lido.custoTotal());
            sugerirProduto(item, fornecedor);
            nota.adicionar(item);
        }
        return NotaEntradaResponse.from(notaRepository.save(nota));
    }

    @Transactional(readOnly = true)
    public Page<NotaEntradaResumo> listar(Pageable pageable) {
        return notaRepository.listar(PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
    }

    @Transactional(readOnly = true)
    public NotaEntradaResponse buscar(Long id) {
        return NotaEntradaResponse.from(notaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nota de entrada", id)));
    }

    @Transactional(readOnly = true)
    public String xml(Long id) {
        return notaRepository.buscarXml(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nota de entrada", id));
    }

    @Transactional(readOnly = true)
    public String chave(Long id) {
        return notaRepository.findById(id).map(NotaEntrada::getChave)
                .orElseThrow(() -> new ResourceNotFoundException("Nota de entrada", id));
    }

    @Transactional
    public NotaEntradaResponse lancar(Long id, LancamentoRequest request) {
        var nota = notaRepository.findByIdComLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nota de entrada", id));
        if (nota.getStatus() != StatusNotaEntrada.PENDENTE) {
            throw new BusinessException("Esta nota já foi lançada no estoque.");
        }

        Map<Long, LancamentoRequest.Item> escolhas = new HashMap<>();
        for (var escolha : request.itens()) {
            if (escolhas.put(escolha.itemId(), escolha) != null) {
                throw new BusinessException("Item repetido na conferência.");
            }
        }
        var faltando = nota.getItens().stream()
                .filter(i -> !escolhas.containsKey(i.getId()))
                .map(i -> String.valueOf(i.getNumeroItem()))
                .toList();
        if (!faltando.isEmpty()) {
            throw new BusinessException("Ligue todos os itens a um produto antes de lançar. Falta: item %s."
                    .formatted(String.join(", ", faltando)));
        }
        if (escolhas.size() != nota.getItens().size()) {
            throw new BusinessException("A conferência tem item que não é desta nota.");
        }

        var documento = "NF-e %d".formatted(nota.getNumero());
        for (var item : nota.getItens()) {
            var escolha = escolhas.get(item.getId());
            var produto = produtoRepository.findById(escolha.produtoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Produto", escolha.produtoId()));
            if (!produto.getAtivo()) {
                throw new BusinessException("Item %d: o produto %s está inativo."
                        .formatted(item.getNumeroItem(), produto.getCodigo()));
            }
            var quantidade = item.getQuantidade().multiply(escolha.fator()).setScale(3, RoundingMode.HALF_UP);
            if (quantidade.signum() <= 0) {
                throw new BusinessException("Item %d: a quantidade convertida ficou zero.".formatted(item.getNumeroItem()));
            }
            var custoUnitario = item.getCustoTotal().divide(quantidade, 4, RoundingMode.HALF_UP);

            movimentacaoService.movimentar(new MovimentacaoRequest(
                    TipoMovimentacao.ENTRADA, MotivoMovimentacao.COMPRA, produto.getId(), quantidade, custoUnitario,
                    nota.getFornecedor().getId(),
                    "Item %d: %s %s de %s".formatted(item.getNumeroItem(),
                            item.getQuantidade().stripTrailingZeros().toPlainString(), item.getUnidade(),
                            item.getDescricao()),
                    documento), nota.getId());

            item.setProduto(produto);
            item.setFator(escolha.fator());
            lembrar(nota.getFornecedor(), item, produto, escolha.fator());
            completarDadosFiscais(produto, item);
        }

        nota.setStatus(StatusNotaEntrada.LANCADA);
        nota.setLancadaPor(usuarioLogado());
        nota.setLancadaEm(LocalDateTime.now());
        // Contas a pagar: uma por duplicata do XML
        var duplicatas = LeitorNfe.ler(nota.getXml().getBytes(java.nio.charset.StandardCharsets.UTF_8)).duplicatas();
        tituloService.gerarDaNotaEntrada(nota, duplicatas, nota.getLancadaPor());
        return NotaEntradaResponse.from(nota);
    }

    /** Só a nota ainda não lançada sai: depois disso, o estoque já foi mexido. */
    @Transactional
    public void excluir(Long id) {
        var nota = notaRepository.findByIdComLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nota de entrada", id));
        if (nota.getStatus() != StatusNotaEntrada.PENDENTE) {
            throw new BusinessException("Nota já lançada no estoque não pode ser excluída.");
        }
        notaRepository.delete(nota);
    }

    @Transactional(readOnly = true)
    public ComprasDoAnoResponse comprasDoAno(int ano) {
        var inicio = LocalDate.of(ano, 1, 1);
        var fim = LocalDate.of(ano, 12, 31);
        return new ComprasDoAnoResponse(ano,
                notaRepository.countByDataEmissaoBetween(inicio, fim),
                notaRepository.somaNoPeriodo(inicio, fim));
    }

    /** De-para do fornecedor primeiro; sem ele, o produto com o mesmo código de barras. */
    private void sugerirProduto(NotaEntradaItem item, Fornecedor fornecedor) {
        var dePara = deParaRepository.findByFornecedor_IdAndCodigoFornecedorAndUnidade(
                fornecedor.getId(), item.getCodigoFornecedor(), item.getUnidade());
        if (dePara.isPresent() && dePara.get().getProduto().getAtivo()) {
            item.setProduto(dePara.get().getProduto());
            item.setFator(dePara.get().getFator());
            return;
        }
        if (item.getGtin() != null) {
            produtoRepository.findByGtin(item.getGtin())
                    .filter(Produto::getAtivo)
                    .ifPresent(p -> {
                        item.setProduto(p);
                        item.setFator(item.getUnidade().equals(p.getUnidadeCompra().name())
                                ? p.getFatorConversao() : BigDecimal.ONE);
                    });
        }
    }

    private void lembrar(Fornecedor fornecedor, NotaEntradaItem item, Produto produto, BigDecimal fator) {
        var dePara = deParaRepository.findByFornecedor_IdAndCodigoFornecedorAndUnidade(
                        fornecedor.getId(), item.getCodigoFornecedor(), item.getUnidade())
                .orElseGet(() -> {
                    var novo = new ProdutoFornecedor();
                    novo.setFornecedor(fornecedor);
                    novo.setCodigoFornecedor(item.getCodigoFornecedor());
                    novo.setUnidade(item.getUnidade());
                    return novo;
                });
        dePara.setProduto(produto);
        dePara.setFator(fator);
        deParaRepository.save(dePara);
    }

    /** NCM e CEST do fornecedor preenchem o produto que ainda não tem. O que já está cadastrado não muda. */
    private void completarDadosFiscais(Produto produto, NotaEntradaItem item) {
        if (produto.getNcm() == null && item.getNcm() != null && !item.getNcm().equals("00000000")) {
            produto.setNcm(item.getNcm());
        }
        if (produto.getCest() == null && item.getCest() != null) {
            produto.setCest(item.getCest());
        }
    }

    private Fornecedor cadastrarFornecedor(NfeLida.Emitente emitente) {
        return fornecedorRepository.save(Fornecedor.builder()
                .razaoSocial(emitente.razaoSocial())
                .cnpj(emitente.cnpj())
                .inscricaoEstadual(emitente.inscricaoEstadual())
                .telefone(emitente.telefone())
                .endereco(emitente.endereco())
                .build());
    }

    private Usuario usuarioLogado() {
        var email = SecurityContextHolder.getContext().getAuthentication().getName();
        return usuarioRepository.findByEmail(email).orElseThrow();
    }

    /** NF-e é sempre UTF-8; o BOM, quando vem, fica de fora. */
    private static String comoTexto(byte[] arquivo) {
        var texto = new String(arquivo, StandardCharsets.UTF_8);
        return texto.startsWith("﻿") ? texto.substring(1) : texto;
    }
}
