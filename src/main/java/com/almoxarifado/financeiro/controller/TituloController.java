package com.almoxarifado.financeiro.controller;

import com.almoxarifado.financeiro.dto.*;
import com.almoxarifado.financeiro.entity.TipoTitulo;
import com.almoxarifado.financeiro.service.TituloService;
import com.almoxarifado.shared.exception.BusinessException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/titulos")
@RequiredArgsConstructor
public class TituloController {

    private static final Set<String> SITUACOES = Set.of("ABERTOS", "VENCIDOS", "PAGOS", "CANCELADOS");

    private final TituloService service;

    /** situacao: ABERTOS, VENCIDOS, PAGOS ou CANCELADOS; vazio traz todos. */
    @GetMapping
    public Page<TituloResponse> listar(@RequestParam TipoTitulo tipo,
                                       @RequestParam(required = false) String situacao,
                                       @RequestParam(required = false) String busca,
                                       @PageableDefault(size = 30, sort = {"vencimento", "id"}, direction = Sort.Direction.ASC) Pageable pageable) {
        if (situacao != null && !situacao.isBlank() && !SITUACOES.contains(situacao)) {
            throw new BusinessException("Situação inválida: " + situacao);
        }
        return service.listar(tipo, situacao == null || situacao.isBlank() ? null : situacao, busca, pageable);
    }

    @GetMapping("/resumo")
    public ResumoTitulosResponse resumo(@RequestParam TipoTitulo tipo) {
        return service.resumo(tipo);
    }

    @GetMapping("/venda/{vendaId}")
    public List<TituloResponse> daVenda(@PathVariable Long vendaId) {
        return service.daVenda(vendaId);
    }

    @GetMapping("/{id}")
    public TituloResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TituloResponse criar(@Valid @RequestBody TituloRequest request) {
        return service.criar(request);
    }

    @PutMapping("/{id}")
    public TituloResponse atualizar(@PathVariable Long id, @Valid @RequestBody TituloRequest request) {
        return service.atualizar(id, request);
    }

    @PostMapping("/{id}/cancelar")
    public TituloResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }

    @PostMapping("/{id}/baixas")
    public TituloResponse baixar(@PathVariable Long id, @Valid @RequestBody BaixaRequest request) {
        return service.baixar(id, request);
    }

    @PostMapping("/{id}/baixas/{baixaId}/estornar")
    public TituloResponse estornarBaixa(@PathVariable Long id, @PathVariable Long baixaId) {
        return service.estornarBaixa(id, baixaId);
    }
}
