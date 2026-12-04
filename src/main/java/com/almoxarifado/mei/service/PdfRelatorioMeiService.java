package com.almoxarifado.mei.service;

import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.mei.dto.PainelMeiResponse;
import com.almoxarifado.shared.documento.Documento;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * Relatório mensal das receitas brutas, no modelo do Anexo X da Resolução CGSN 140/2018,
 * e o resumo anual que serve de base para a DASN-Simei. A loja só revende mercadorias:
 * indústria e serviços saem zerados.
 */
@Service
public class PdfRelatorioMeiService {

    private static final Locale BR = Locale.forLanguageTag("pt-BR");
    private static final Color AZUL = new Color(30, 64, 120);
    private static final Color CINZA = new Color(240, 243, 248);
    private static final Color BORDA = new Color(200, 200, 200);
    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, Color.BLACK);
    private static final Font NEGRITO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
    private static final Font BRANCA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
    private static final Font PEQUENA = FontFactory.getFont(FontFactory.HELVETICA, 7, new Color(110, 110, 110));

    public byte[] mensal(Empresa empresa, int ano, PainelMeiResponse.Mes mes) {
        var saida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 50, 50);
        PdfWriter.getInstance(doc, saida);
        doc.open();

        titulo(doc, "RELATÓRIO MENSAL DAS RECEITAS BRUTAS");
        identificacao(doc, empresa, "Período de apuração: " + nomeMes(mes.mes()) + " de " + ano);

        PdfPTable t = tabela();
        secao(t, "RECEITA BRUTA MENSAL – REVENDA DE MERCADORIAS (COMÉRCIO)");
        linha(t, "I – Revenda de mercadorias com dispensa de emissão de documento fiscal", mes.semDocumento(), false);
        linha(t, "II – Revenda de mercadorias com documento fiscal emitido", mes.comDocumento(), false);
        linha(t, "III – Total das receitas com revenda de mercadorias (I + II)", mes.receita(), true);
        secao(t, "RECEITA BRUTA MENSAL – VENDA DE PRODUTOS INDUSTRIALIZADOS (INDÚSTRIA)");
        linha(t, "IV – Venda de produtos industrializados com dispensa de emissão de documento fiscal", BigDecimal.ZERO, false);
        linha(t, "V – Venda de produtos industrializados com documento fiscal emitido", BigDecimal.ZERO, false);
        linha(t, "VI – Total das receitas com venda de produtos industrializados (IV + V)", BigDecimal.ZERO, true);
        secao(t, "RECEITA BRUTA MENSAL – PRESTAÇÃO DE SERVIÇOS");
        linha(t, "VII – Receita com prestação de serviços com dispensa de emissão de documento fiscal", BigDecimal.ZERO, false);
        linha(t, "VIII – Receita com prestação de serviços com documento fiscal emitido", BigDecimal.ZERO, false);
        linha(t, "IX – Total das receitas com prestação de serviços (VII + VIII)", BigDecimal.ZERO, true);
        linhaFinal(t, "X – Total geral das receitas brutas no mês (III + VI + IX)", mes.receita());
        doc.add(t);

        if (mes.devolucoes().signum() > 0) {
            doc.add(new Paragraph("Já descontadas as devoluções do mês: " + moeda(mes.devolucoes()) + ".", PEQUENA));
        }
        doc.add(new Paragraph("\n\nLOCAL E DATA: ____________________________________________", NORMAL));
        doc.add(new Paragraph("\n\nASSINATURA DO EMPRESÁRIO: ____________________________________________", NORMAL));
        doc.add(new Paragraph("\n\nENCONTRAM-SE ANEXADOS A ESTE RELATÓRIO:", NEGRITO));
        doc.add(new Paragraph("- Os documentos fiscais comprobatórios das entradas de mercadorias e serviços tomados referentes ao período;", NORMAL));
        doc.add(new Paragraph("- As notas fiscais relativas às operações ou prestações realizadas eventualmente emitidas.", NORMAL));
        rodape(doc);
        doc.close();
        return saida.toByteArray();
    }

    public byte[] anual(Empresa empresa, PainelMeiResponse painel) {
        var saida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 50, 50);
        PdfWriter.getInstance(doc, saida);
        doc.open();

        titulo(doc, "RESUMO ANUAL DAS RECEITAS BRUTAS – " + painel.ano());
        identificacao(doc, empresa, "Base para a Declaração Anual do SIMEI (DASN-Simei)");

        PdfPTable meses = new PdfPTable(5);
        meses.setWidthPercentage(100);
        meses.setWidths(new float[]{22, 20, 20, 18, 20});
        meses.setSpacingBefore(6);
        for (String c : new String[]{"Mês", "Sem documento fiscal", "Com documento fiscal", "Devoluções", "Receita bruta"}) {
            PdfPCell cell = new PdfPCell(new Phrase(c, BRANCA));
            cell.setBackgroundColor(AZUL);
            cell.setPadding(5);
            cell.setBorderColor(Color.WHITE);
            cell.setHorizontalAlignment(c.equals("Mês") ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            meses.addCell(cell);
        }
        BigDecimal sem = BigDecimal.ZERO, com = BigDecimal.ZERO, dev = BigDecimal.ZERO;
        for (var m : painel.mensal()) {
            boolean fora = painel.anoDeInicio() && m.mes() < painel.mesInicial();
            celula(meses, nomeMes(m.mes()) + (fora ? " (antes da abertura)" : ""), Element.ALIGN_LEFT, m.mes() % 2 == 0);
            celula(meses, moeda(m.semDocumento()), Element.ALIGN_RIGHT, m.mes() % 2 == 0);
            celula(meses, moeda(m.comDocumento()), Element.ALIGN_RIGHT, m.mes() % 2 == 0);
            celula(meses, moeda(m.devolucoes()), Element.ALIGN_RIGHT, m.mes() % 2 == 0);
            celula(meses, moeda(m.receita()), Element.ALIGN_RIGHT, m.mes() % 2 == 0);
            sem = sem.add(m.semDocumento());
            com = com.add(m.comDocumento());
            dev = dev.add(m.devolucoes());
        }
        for (String v : new String[]{"Total", moeda(sem), moeda(com), moeda(dev), moeda(painel.receita())}) {
            PdfPCell cell = new PdfPCell(new Phrase(v, NEGRITO));
            cell.setPadding(5);
            cell.setBorderColor(BORDA);
            cell.setHorizontalAlignment(v.equals("Total") ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            meses.addCell(cell);
        }
        doc.add(meses);

        doc.add(new Paragraph("\nPARA A DECLARAÇÃO", NEGRITO));
        PdfPTable t = tabela();
        linha(t, "Receita bruta total do ano", painel.receita(), true);
        linha(t, "Receita de comércio, indústria e transporte (sujeita ao ICMS)", painel.receita(), false);
        linha(t, "Receita de prestação de serviços (sujeita ao ISS)", BigDecimal.ZERO, false);
        doc.add(t);
        doc.add(new Paragraph("Teve empregado no ano? Responda na declaração; o sistema não controla folha.", PEQUENA));

        doc.add(new Paragraph("\nLIMITE DO ANO", NEGRITO));
        PdfPTable l = tabela();
        String rotulo = painel.anoDeInicio()
                ? "Limite proporcional (%d meses, a partir de %s)".formatted(painel.meses(), nomeMes(painel.mesInicial()).toLowerCase(BR))
                : "Limite anual";
        linha(l, rotulo, painel.limite(), false);
        linha(l, "Receita bruta do ano", painel.receita(), false);
        linhaTexto(l, "Usado do limite", painel.percentual().toPlainString().replace('.', ',') + "%");
        doc.add(l);
        doc.add(new Paragraph("Fonte do limite: " + painel.fonteLimite() + ".", PEQUENA));

        rodape(doc);
        doc.close();
        return saida.toByteArray();
    }

    // ---- apoio ----

    private static void titulo(Document doc, String texto) {
        Paragraph p = new Paragraph(texto, TITULO);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingAfter(12);
        doc.add(p);
    }

    private static void identificacao(Document doc, Empresa empresa, String linha) {
        PdfPTable t = tabela();
        linhaTexto(t, "CNPJ", Documento.formatar(empresa.getCnpj()));
        linhaTexto(t, "Empreendedor individual", empresa.getRazaoSocial());
        PdfPCell cell = new PdfPCell(new Phrase(linha, NEGRITO));
        cell.setColspan(2);
        cell.setPadding(5);
        cell.setBorderColor(BORDA);
        t.addCell(cell);
        t.setSpacingAfter(10);
        doc.add(t);
    }

    private static PdfPTable tabela() {
        PdfPTable t = new PdfPTable(2);
        t.setWidthPercentage(100);
        t.setWidths(new float[]{75, 25});
        return t;
    }

    private static void secao(PdfPTable t, String texto) {
        PdfPCell cell = new PdfPCell(new Phrase(texto, BRANCA));
        cell.setColspan(2);
        cell.setBackgroundColor(AZUL);
        cell.setPadding(5);
        cell.setBorderColor(AZUL);
        t.addCell(cell);
    }

    private static void linha(PdfPTable t, String rotulo, BigDecimal valor, boolean destaque) {
        Font f = destaque ? NEGRITO : NORMAL;
        PdfPCell r = new PdfPCell(new Phrase(rotulo, f));
        PdfPCell v = new PdfPCell(new Phrase(moeda(valor), f));
        for (PdfPCell c : new PdfPCell[]{r, v}) {
            c.setPadding(5);
            c.setBorderColor(BORDA);
            if (destaque) c.setBackgroundColor(CINZA);
        }
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(r);
        t.addCell(v);
    }

    private static void linhaTexto(PdfPTable t, String rotulo, String valor) {
        PdfPCell r = new PdfPCell(new Phrase(rotulo, NORMAL));
        PdfPCell v = new PdfPCell(new Phrase(valor, NEGRITO));
        for (PdfPCell c : new PdfPCell[]{r, v}) {
            c.setPadding(5);
            c.setBorderColor(BORDA);
        }
        t.addCell(r);
        t.addCell(v);
    }

    private static void linhaFinal(PdfPTable t, String rotulo, BigDecimal valor) {
        PdfPCell r = new PdfPCell(new Phrase(rotulo, BRANCA));
        PdfPCell v = new PdfPCell(new Phrase(moeda(valor), BRANCA));
        for (PdfPCell c : new PdfPCell[]{r, v}) {
            c.setPadding(6);
            c.setBackgroundColor(AZUL);
            c.setBorderColor(AZUL);
        }
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(r);
        t.addCell(v);
    }

    private static void celula(PdfPTable t, String texto, int alinhamento, boolean par) {
        PdfPCell c = new PdfPCell(new Phrase(texto, NORMAL));
        c.setPadding(4);
        c.setBorderColor(BORDA);
        c.setHorizontalAlignment(alinhamento);
        if (par) c.setBackgroundColor(CINZA);
        t.addCell(c);
    }

    private static void rodape(Document doc) {
        Paragraph p = new Paragraph("\nGerado pelo sistema em "
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                + ". Receita bruta: vendas faturadas menos devoluções, já com os descontos dados na venda. Confira com o contador.",
                PEQUENA);
        p.setAlignment(Element.ALIGN_CENTER);
        doc.add(p);
    }

    private static String nomeMes(int mes) {
        String nome = java.time.Month.of(mes).getDisplayName(TextStyle.FULL, BR);
        return Character.toUpperCase(nome.charAt(0)) + nome.substring(1);
    }

    private static String moeda(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(BR).format(valor).replace(' ', ' ');
    }
}
