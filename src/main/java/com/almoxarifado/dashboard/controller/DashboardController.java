package com.almoxarifado.dashboard.controller;

import com.almoxarifado.dashboard.dto.DashboardResponse;
import com.almoxarifado.dashboard.dto.VendasPeriodoResponse;
import com.almoxarifado.dashboard.service.DashboardService;
import com.almoxarifado.dashboard.service.VendasPeriodoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Resumo da loja para a tela de início")
@SecurityRequirement(name = "bearerAuth")
public class DashboardController {

    private final DashboardService dashboardService;
    private final VendasPeriodoService vendasPeriodoService;

    @GetMapping
    @Operation(summary = "Resumo do estoque e produtos abaixo do mínimo")
    public DashboardResponse obter() {
        return dashboardService.obter();
    }

    @GetMapping("/vendas")
    @Operation(summary = "Vendas por dia ou por mês, formas de pagamento e produtos mais vendidos")
    public VendasPeriodoResponse vendas(@RequestParam(defaultValue = "DIAS_30") VendasPeriodoResponse.Periodo periodo) {
        return vendasPeriodoService.vendas(periodo);
    }
}
