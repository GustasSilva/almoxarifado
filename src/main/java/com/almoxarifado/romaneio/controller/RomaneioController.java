package com.almoxarifado.romaneio.controller;

import com.almoxarifado.romaneio.dto.RomaneioRequest;
import com.almoxarifado.romaneio.dto.RomaneioResponse;
import com.almoxarifado.romaneio.service.RomaneioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/romaneios")
@RequiredArgsConstructor
@Tag(name = "Romaneios", description = "Documento interno, sem valor fiscal e sem efeito no estoque")
@SecurityRequirement(name = "bearerAuth")
public class RomaneioController {

    private final RomaneioService romaneioService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Emitir romaneio")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERADOR')")
    public RomaneioResponse emitir(@Valid @RequestBody RomaneioRequest request) {
        return romaneioService.emitir(request);
    }

    @GetMapping
    @Operation(summary = "Listar romaneios")
    public Page<RomaneioResponse> listar(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return romaneioService.listar(pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar romaneio por ID")
    public RomaneioResponse buscarPorId(@PathVariable Long id) {
        return romaneioService.buscarPorId(id);
    }

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Baixar o PDF do romaneio")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Long id) {
        byte[] pdf = romaneioService.gerarPdf(id);
        var romaneio = romaneioService.buscarPorId(id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment",
                "romaneio-%s.pdf".formatted(romaneio.numero()));

        return ResponseEntity.ok()
                .headers(headers)
                .body(pdf);
    }
}
