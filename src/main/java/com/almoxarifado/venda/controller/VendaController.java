package com.almoxarifado.venda.controller;

import com.almoxarifado.venda.dto.*;
import com.almoxarifado.venda.entity.StatusVenda;
import com.almoxarifado.venda.service.VendaService;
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

@RestController
@RequestMapping("/api/vendas")
@RequiredArgsConstructor
@Tag(name = "Vendas", description = "Balcão, orçamento e pedido: um fluxo só, o estoque baixa no faturamento")
@SecurityRequirement(name = "bearerAuth")
public class VendaController {

    private final VendaService service;

    @GetMapping
    @Operation(summary = "Listar vendas, das mais novas para as mais antigas")
    public Page<VendaResumo> listar(@RequestParam(required = false) StatusVenda status,
                                    @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return service.listar(status, pageable);
    }

    @GetMapping("/{id}")
    public VendaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping("/balcao")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Venda rápida no balcão: fatura e entrega na hora")
    public VendaResponse balcao(@Valid @RequestBody BalcaoRequest request) {
        return service.venderNoBalcao(request);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Criar orçamento (não mexe no estoque)")
    public VendaResponse criar(@Valid @RequestBody VendaRequest request) {
        return service.criarOrcamento(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Alterar orçamento")
    public VendaResponse atualizar(@PathVariable Long id, @Valid @RequestBody VendaRequest request) {
        return service.atualizarOrcamento(id, request);
    }

    @PostMapping("/{id}/confirmar")
    @Operation(summary = "Confirmar o pedido: reserva o estoque")
    public VendaResponse confirmar(@PathVariable Long id) {
        return service.confirmar(id);
    }

    @PostMapping("/{id}/faturar")
    @Operation(summary = "Faturar: baixa o estoque físico. Com chave, nota emitida fora do sistema")
    public VendaResponse faturar(@PathVariable Long id, @RequestBody(required = false) FaturamentoRequest request) {
        return service.faturar(id, request);
    }

    @PostMapping("/{id}/entregar")
    public VendaResponse entregar(@PathVariable Long id) {
        return service.entregar(id);
    }

    @PostMapping("/{id}/nota")
    @Operation(summary = "Informar a nota emitida depois do faturamento (não mexe no estoque)")
    public VendaResponse informarNota(@PathVariable Long id, @RequestBody FaturamentoRequest request) {
        return service.informarNota(id, request);
    }

    @PostMapping("/{id}/cancelar")
    @Operation(summary = "Cancelar orçamento ou pedido confirmado (devolve a reserva)")
    public VendaResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }

    @PostMapping("/{id}/devolucao")
    @Operation(summary = "Devolução do cliente: os itens voltam para o estoque")
    public VendaResponse devolver(@PathVariable Long id, @Valid @RequestBody DevolucaoRequest request) {
        return service.devolver(id, request);
    }

    @GetMapping("/{id}/pdf")
    @Operation(summary = "Orçamento, ou romaneio de separação e entrega do pedido, em PDF")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        var venda = service.buscar(id);
        String nome = (venda.status() == StatusVenda.ORCAMENTO ? "orcamento-" : "pedido-") + venda.numero() + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
                .body(service.pdf(id));
    }
}
