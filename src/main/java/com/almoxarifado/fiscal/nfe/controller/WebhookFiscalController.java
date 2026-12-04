package com.almoxarifado.fiscal.nfe.controller;

import com.almoxarifado.fiscal.nfe.service.ProcessadorFiscal;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Aviso da API fiscal de que a nota mudou. Fica fora do login; vale só com o token combinado no cadastro
 * do webhook (FISCAL_WEBHOOK_TOKEN). O aviso só adianta a consulta: o resultado vem sempre da própria API.
 */
@Hidden
@RestController
@RequestMapping("/api/fiscal/webhook")
public class WebhookFiscalController {

    static final String CABECALHO = "X-Fiscal-Token";

    private final ProcessadorFiscal processador;
    private final byte[] token;

    public WebhookFiscalController(ProcessadorFiscal processador, @Value("${fiscal.webhook-token:}") String token) {
        this.processador = processador;
        this.token = token.trim().getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping
    public ResponseEntity<Void> receber(@RequestHeader(value = CABECALHO, required = false) String recebido,
                                        @RequestBody(required = false) JsonNode corpo) {
        if (token.length == 0 || recebido == null
                || !MessageDigest.isEqual(token, recebido.trim().getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(401).build();
        }
        String referencia = corpo == null ? null : corpo.path("ref").asText(null);
        if (referencia != null && !referencia.isBlank()) {
            processador.antecipar(referencia);
        }
        return ResponseEntity.noContent().build();
    }
}
