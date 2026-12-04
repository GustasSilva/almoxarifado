package com.almoxarifado.fiscal.nfe.controller;

import com.almoxarifado.fiscal.nfe.dto.*;
import com.almoxarifado.fiscal.nfe.service.NotaFiscalService;
import com.almoxarifado.venda.dto.DevolucaoRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notas-fiscais")
@RequiredArgsConstructor
@Tag(name = "Notas fiscais", description = "Emissão de NF-e pela API fiscal")
public class NotaFiscalController {

    private final NotaFiscalService service;

    @GetMapping("/configuracao")
    public ConfiguracaoFiscalResponse configuracao() {
        return service.configuracao();
    }

    @GetMapping
    public Page<NotaFiscalResumo> listar(@RequestParam(required = false) Long vendaId,
                                         @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listar(vendaId, pageable);
    }

    @GetMapping("/{id}")
    public NotaFiscalResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    /** Fatura o pedido confirmado com NF-e. */
    @PostMapping("/venda/{vendaId}")
    @ResponseStatus(HttpStatus.CREATED)
    public NotaFiscalResponse emitirVenda(@PathVariable Long vendaId) {
        return service.emitirVenda(vendaId);
    }

    @PostMapping("/devolucao/{vendaId}")
    @ResponseStatus(HttpStatus.CREATED)
    public NotaFiscalResponse emitirDevolucao(@PathVariable Long vendaId, @Valid @RequestBody DevolucaoRequest request) {
        return service.emitirDevolucao(vendaId, request);
    }

    @PostMapping("/{id}/cancelar")
    public NotaFiscalResponse cancelar(@PathVariable Long id, @Valid @RequestBody CancelamentoRequest request) {
        return service.cancelar(id, request.justificativa());
    }

    @PostMapping("/{id}/carta-correcao")
    public NotaFiscalResponse cartaCorrecao(@PathVariable Long id, @Valid @RequestBody CartaCorrecaoRequest request) {
        return service.cartaCorrecao(id, request.correcao());
    }

    @PostMapping("/{id}/email")
    public NotaFiscalResponse email(@PathVariable Long id, @Valid @RequestBody(required = false) EmailRequest request) {
        return service.enviarEmail(id, request == null ? null : request.email());
    }

    @GetMapping("/{id}/danfe")
    public ResponseEntity<byte[]> danfe(@PathVariable Long id) {
        return arquivo(service.danfe(id), "danfe-" + id + ".pdf", MediaType.APPLICATION_PDF, true);
    }

    @GetMapping("/{id}/xml")
    public ResponseEntity<byte[]> xml(@PathVariable Long id) {
        var arquivo = service.xml(id);
        return arquivo(arquivo.conteudo(), arquivo.nome(), MediaType.APPLICATION_XML, false);
    }

    @GetMapping("/{id}/eventos/{eventoId}/xml")
    public ResponseEntity<byte[]> xmlEvento(@PathVariable Long id, @PathVariable Long eventoId) {
        var arquivo = service.xmlEvento(id, eventoId);
        return arquivo(arquivo.conteudo(), arquivo.nome(), MediaType.APPLICATION_XML, false);
    }

    @GetMapping("/{id}/eventos/{eventoId}/pdf")
    public ResponseEntity<byte[]> pdfEvento(@PathVariable Long id, @PathVariable Long eventoId) {
        return arquivo(service.pdfEvento(id, eventoId), "carta-correcao-" + eventoId + ".pdf", MediaType.APPLICATION_PDF, true);
    }

    private static ResponseEntity<byte[]> arquivo(byte[] conteudo, String nome, MediaType tipo, boolean abrirNoNavegador) {
        var disposicao = (abrirNoNavegador ? ContentDisposition.inline() : ContentDisposition.attachment()).filename(nome).build();
        return ResponseEntity.ok()
                .contentType(tipo)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
                .body(conteudo);
    }
}
