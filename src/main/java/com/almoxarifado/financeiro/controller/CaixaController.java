package com.almoxarifado.financeiro.controller;

import com.almoxarifado.financeiro.dto.CaixaRequests;
import com.almoxarifado.financeiro.dto.CaixaResponse;
import com.almoxarifado.financeiro.service.CaixaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/caixa")
@RequiredArgsConstructor
public class CaixaController {

    private final CaixaService service;

    @GetMapping("/atual")
    public CaixaRequests.Atual atual() {
        return new CaixaRequests.Atual(service.atual().orElse(null));
    }

    @GetMapping("/fechados")
    public Page<CaixaResponse> fechados(@PageableDefault(size = 20) Pageable pageable) {
        return service.fechados(pageable);
    }

    @GetMapping("/{id}")
    public CaixaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping("/abrir")
    public CaixaResponse abrir(@Valid @RequestBody CaixaRequests.Abertura request) {
        return service.abrir(request.valorInicial());
    }

    @PostMapping("/suprimento")
    public CaixaResponse suprimento(@Valid @RequestBody CaixaRequests.Movimento request) {
        return service.suprimento(request.valor(), request.descricao());
    }

    @PostMapping("/sangria")
    public CaixaResponse sangria(@Valid @RequestBody CaixaRequests.Movimento request) {
        return service.sangria(request.valor(), request.descricao());
    }

    @PostMapping("/fechar")
    public CaixaResponse fechar(@Valid @RequestBody CaixaRequests.Fechamento request) {
        return service.fechar(request.valorContado(), request.observacao());
    }
}
