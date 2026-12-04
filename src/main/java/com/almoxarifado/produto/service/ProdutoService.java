package com.almoxarifado.produto.service;

import com.almoxarifado.categoria.repository.CategoriaRepository;
import com.almoxarifado.produto.dto.ProdutoRequest;
import com.almoxarifado.produto.dto.ProdutoResponse;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.produto.repository.ProdutoRepository;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProdutoService {

    private final ProdutoRepository produtoRepository;
    private final CategoriaRepository categoriaRepository;

    @Transactional(readOnly = true)
    public Page<ProdutoResponse> listar(Pageable pageable) {
        return produtoRepository.findAll(pageable).map(ProdutoResponse::from);
    }

    @Transactional(readOnly = true)
    public ProdutoResponse buscarPorId(Long id) {
        return ProdutoResponse.from(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public ProdutoResponse buscarPorCodigo(String codigo) {
        return produtoRepository.findByCodigo(codigo)
                .map(ProdutoResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Produto com código " + codigo + " não encontrado."));
    }

    @Transactional(readOnly = true)
    public ProdutoResponse buscarPorLeitura(String valor) {
        return produtoRepository.buscarPorLeitura(valor.trim())
                .filter(Produto::getAtivo)
                .map(ProdutoResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Nenhum produto ativo com o código " + valor.trim() + "."));
    }

    @Transactional(readOnly = true)
    public List<ProdutoResponse> listarAbaixoDoMinimo() {
        return produtoRepository.findAbaixoDoEstoqueMinimo()
                .stream()
                .map(ProdutoResponse::from)
                .toList();
    }

    @Transactional
    public ProdutoResponse criar(ProdutoRequest request) {
        return salvar(new Produto(), request);
    }

    @Transactional
    public ProdutoResponse atualizar(Long id, ProdutoRequest request) {
        return salvar(buscarParaAlterar(id), request);
    }

    @Transactional
    public void desativar(Long id) {
        buscarParaAlterar(id).setAtivo(false);
    }

    @Transactional
    public void reativar(Long id) {
        buscarParaAlterar(id).setAtivo(true);
    }

    private ProdutoResponse salvar(Produto produto, ProdutoRequest request) {
        if (!request.codigo().equals(produto.getCodigo()) && produtoRepository.existsByCodigo(request.codigo())) {
            throw new BusinessException("Já existe um produto com o código: " + request.codigo());
        }
        if (request.gtin() != null
                && !request.gtin().equals(produto.getGtin())
                && produtoRepository.existsByGtin(request.gtin())) {
            throw new BusinessException("Já existe um produto com o código de barras: " + request.gtin());
        }
        if (request.unidadeCompra() == request.unidadeMedida()
                && request.fatorConversao().compareTo(BigDecimal.ONE) != 0) {
            throw new BusinessException("Com a mesma unidade de compra e de venda, o fator de conversão deve ser 1.");
        }

        produto.setCodigo(request.codigo());
        produto.setNome(request.nome());
        produto.setDescricao(request.descricao());
        produto.setCategoria(request.categoriaId() == null ? null
                : categoriaRepository.findById(request.categoriaId())
                        .orElseThrow(() -> new ResourceNotFoundException("Categoria", request.categoriaId())));
        produto.setUnidadeMedida(request.unidadeMedida());
        produto.setUnidadeCompra(request.unidadeCompra());
        produto.setFatorConversao(request.fatorConversao());
        produto.setEstoqueMinimo(request.estoqueMinimo());
        produto.setPrecoCusto(request.precoCusto());
        produto.setPrecoVenda(request.precoVenda());
        produto.setNcm(request.ncm());
        produto.setCest(request.cest());
        produto.setOrigem(request.origem());
        produto.setGtin(request.gtin());
        produto.setSujeitoSt(request.sujeitoSt());
        produto.setPesoKg(request.pesoKg());
        return ProdutoResponse.from(produtoRepository.save(produto));
    }

    /** Trava a linha: o UPDATE grava todas as colunas e não pode sobrescrever o saldo de uma movimentação simultânea. */
    private Produto buscarParaAlterar(Long id) {
        return produtoRepository.findByIdComLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id));
    }

    Produto buscarEntidade(Long id) {
        return produtoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produto", id));
    }
}
