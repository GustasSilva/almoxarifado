package com.almoxarifado.entrada.controller;

import com.almoxarifado.entrada.dto.ComprasDoAnoResponse;
import com.almoxarifado.entrada.dto.LancamentoRequest;
import com.almoxarifado.entrada.dto.NotaEntradaResponse;
import com.almoxarifado.entrada.dto.NotaEntradaResumo;
import com.almoxarifado.entrada.service.NotaEntradaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/notas-entrada")
@RequiredArgsConstructor
@Tag(name = "Entrada por XML", description = "Importação e conferência das NF-e de compra")
@SecurityRequirement(name = "bearerAuth")
public class NotaEntradaController {

    private final NotaEntradaService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Importar o XML autorizado de uma NF-e de compra (ainda não mexe no estoque)")
    public NotaEntradaResponse importar(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return service.importar(arquivo.getBytes());
    }

    @GetMapping
    @Operation(summary = "Listar as notas de entrada, das mais recentes para as mais antigas")
    public Page<NotaEntradaResumo> listar(@ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return service.listar(pageable);
    }

    @GetMapping("/compras-do-ano")
    @Operation(summary = "Total das notas de compra emitidas no ano")
    public ComprasDoAnoResponse comprasDoAno(@RequestParam(required = false) Integer ano) {
        return service.comprasDoAno(ano != null ? ano : LocalDate.now().getYear());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Nota com os itens, para a conferência")
    public NotaEntradaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @GetMapping("/{id}/xml")
    @Operation(summary = "Baixar o XML original da nota")
    public ResponseEntity<byte[]> xml(@PathVariable Long id) {
        var conteudo = service.xml(id).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(service.chave(id) + "-nfe.xml").build().toString())
                .body(conteudo);
    }

    @PostMapping("/{id}/lancar")
    @Operation(summary = "Lançar a nota no estoque com os produtos e fatores conferidos")
    public NotaEntradaResponse lancar(@PathVariable Long id, @Valid @RequestBody LancamentoRequest request) {
        return service.lancar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Excluir uma nota importada que ainda não foi lançada")
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
