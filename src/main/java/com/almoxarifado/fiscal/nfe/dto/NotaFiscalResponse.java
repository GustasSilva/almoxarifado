package com.almoxarifado.fiscal.nfe.dto;

import com.almoxarifado.fiscal.nfe.entity.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record NotaFiscalResponse(
        Long id,
        Long vendaId,
        FinalidadeNota finalidade,
        StatusNotaFiscal status,
        AmbienteFiscal ambiente,
        String provedor,
        Integer numero,
        Integer serie,
        String chave,
        String protocolo,
        String destinatario,
        BigDecimal valorTotal,
        String mensagem,
        boolean temDanfe,
        boolean temXml,
        String emailDestino,
        LocalDateTime emailEnviadoEm,
        String criadoPor,
        LocalDateTime criadoEm,
        LocalDateTime autorizadaEm,
        LocalDateTime canceladaEm,
        List<Evento> eventos
) {
    public record Evento(Long id, TipoEvento tipo, Integer sequencia, String texto, String mensagem, boolean temXml,
                         boolean temPdf, String criadoPor, LocalDateTime criadoEm) {}

    public static NotaFiscalResponse from(NotaFiscal n) {
        return new NotaFiscalResponse(
                n.getId(), n.getVendaId(), n.getFinalidade(), n.getStatus(), n.getAmbiente(), n.getProvedor(),
                n.getNumero(), n.getSerie(), n.getChave(), n.getProtocolo(), n.getDestinatario(), n.getValorTotal(),
                n.getMensagem(), n.getDanfe() != null || n.getCaminhoDanfe() != null,
                n.getXml() != null || n.getCaminhoXml() != null, n.getEmailDestino(), n.getEmailEnviadoEm(),
                n.getCriadoPor().getNome(), n.getCriadoEm(), n.getAutorizadaEm(), n.getCanceladaEm(),
                n.getEventos().stream().map(e -> new Evento(e.getId(), e.getTipo(), e.getSequencia(), e.getTexto(),
                        e.getMensagem(), e.getXml() != null || e.getCaminhoXml() != null,
                        e.getPdf() != null || e.getCaminhoPdf() != null, e.getCriadoPor().getNome(), e.getCriadoEm())).toList());
    }
}
