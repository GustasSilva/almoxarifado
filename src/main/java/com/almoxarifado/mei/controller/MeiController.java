package com.almoxarifado.mei.controller;

import com.almoxarifado.empresa.service.EmpresaService;
import com.almoxarifado.mei.dto.PainelMeiResponse;
import com.almoxarifado.mei.service.MeiService;
import com.almoxarifado.mei.service.PdfRelatorioMeiService;
import com.almoxarifado.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mei")
@RequiredArgsConstructor
public class MeiController {

    private final MeiService meiService;
    private final PdfRelatorioMeiService pdfService;
    private final EmpresaService empresaService;

    @GetMapping("/painel")
    public PainelMeiResponse painel(@RequestParam(required = false) Integer ano) {
        return meiService.painel(ano == null ? meiService.anoPadrao() : ano);
    }

    @GetMapping("/relatorio-mensal")
    public ResponseEntity<byte[]> mensal(@RequestParam int ano, @RequestParam int mes) {
        if (mes < 1 || mes > 12) {
            throw new BusinessException("Mês inválido.");
        }
        var painel = meiService.painel(ano);
        byte[] pdf = pdfService.mensal(empresaService.emitente(), ano, painel.mensal().get(mes - 1));
        return pdf(pdf, "relatorio-mensal-%d-%02d.pdf".formatted(ano, mes));
    }

    @GetMapping("/relatorio-anual")
    public ResponseEntity<byte[]> anual(@RequestParam int ano) {
        byte[] pdf = pdfService.anual(empresaService.emitente(), meiService.painel(ano));
        return pdf(pdf, "resumo-anual-%d.pdf".formatted(ano));
    }

    private static ResponseEntity<byte[]> pdf(byte[] conteudo, String nome) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + nome + "\"")
                .body(conteudo);
    }
}
