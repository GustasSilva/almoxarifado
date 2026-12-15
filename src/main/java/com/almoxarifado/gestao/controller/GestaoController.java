package com.almoxarifado.gestao.controller;

import com.almoxarifado.gestao.dto.AnaliseProdutosResponse;
import com.almoxarifado.gestao.dto.SugestaoCompraResponse;
import com.almoxarifado.gestao.service.GestaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/gestao")
@RequiredArgsConstructor
public class GestaoController {

    private final GestaoService service;

    @GetMapping("/produtos")
    public AnaliseProdutosResponse produtos(@RequestParam(required = false) LocalDate inicio,
                                            @RequestParam(required = false) LocalDate fim) {
        return service.analise(inicio, fim);
    }

    @GetMapping("/sugestao-compra")
    public SugestaoCompraResponse sugestaoDeCompra(@RequestParam(defaultValue = "30") int dias) {
        return service.sugestaoDeCompra(dias);
    }
}
