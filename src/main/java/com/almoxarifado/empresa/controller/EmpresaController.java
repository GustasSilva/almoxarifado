package com.almoxarifado.empresa.controller;

import com.almoxarifado.empresa.dto.EmpresaRequest;
import com.almoxarifado.empresa.dto.EmpresaResponse;
import com.almoxarifado.empresa.service.EmpresaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/empresa")
@RequiredArgsConstructor
@Tag(name = "Empresa", description = "Dados do emitente")
@SecurityRequirement(name = "bearerAuth")
public class EmpresaController {

    private final EmpresaService empresaService;

    @GetMapping
    @Operation(summary = "Buscar os dados da empresa")
    public EmpresaResponse buscar() {
        return empresaService.buscar();
    }

    @PutMapping
    @Operation(summary = "Cadastrar ou atualizar os dados da empresa")
    @PreAuthorize("hasRole('ADMIN')")
    public EmpresaResponse salvar(@Valid @RequestBody EmpresaRequest request) {
        return empresaService.salvar(request);
    }
}
