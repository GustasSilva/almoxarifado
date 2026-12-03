package com.almoxarifado.romaneio.service;

import com.almoxarifado.movimentacao.entity.TipoMovimentacao;
import com.almoxarifado.romaneio.entity.Romaneio;
import com.almoxarifado.romaneio.entity.RomaneioItem;
import com.almoxarifado.shared.documento.Texto;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class PdfRomaneioService {

    private static final DateTimeFormatter FMT_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color COR_CABECALHO = new Color(30, 64, 120);
    private static final Color COR_LINHA_PAR = new Color(240, 245, 252);

    public byte[] gerar(Romaneio romaneio) {
        var saida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 40, 40, 50, 50);
        PdfWriter.getInstance(doc, saida);
        doc.open();

        addCabecalho(doc, romaneio);
        doc.add(Chunk.NEWLINE);
        addDadosEmitente(doc, romaneio);
        doc.add(Chunk.NEWLINE);
        addDadosDestinatario(doc, romaneio);
        doc.add(Chunk.NEWLINE);
        addTabelaItens(doc, romaneio);
        doc.add(Chunk.NEWLINE);
        addRodape(doc, romaneio);

        doc.close();
        return saida.toByteArray();
    }

    private void addCabecalho(Document doc, Romaneio romaneio) throws DocumentException {
        Font fontTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.WHITE);
        Font fontSub = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);

        PdfPTable headerTable = new PdfPTable(2);
        headerTable.setWidthPercentage(100);
        headerTable.setWidths(new float[]{70, 30});

        PdfPCell cellTitulo = new PdfPCell();
        cellTitulo.setBorder(Rectangle.NO_BORDER);
        cellTitulo.setPadding(8);
        cellTitulo.setBackgroundColor(COR_CABECALHO);
        Paragraph titulo = new Paragraph("ROMANEIO", fontTitulo);
        titulo.setAlignment(Element.ALIGN_LEFT);
        cellTitulo.addElement(titulo);

        PdfPCell cellNumero = new PdfPCell();
        cellNumero.setBorder(Rectangle.NO_BORDER);
        cellNumero.setPadding(8);
        cellNumero.setBackgroundColor(COR_CABECALHO);
        cellNumero.setHorizontalAlignment(Element.ALIGN_RIGHT);
        cellNumero.setVerticalAlignment(Element.ALIGN_MIDDLE);
        Font fontNf = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.WHITE);
        cellNumero.addElement(new Paragraph("Nº " + romaneio.getNumero(), fontNf));
        cellNumero.addElement(new Paragraph("Emissão: " + romaneio.getDataEmissao().format(FMT_DATA), fontSub));
        cellNumero.addElement(new Paragraph("Tipo: " + (romaneio.getTipo() == TipoMovimentacao.SAIDA ? "Saída" : "Entrada"), fontSub));

        headerTable.addCell(cellTitulo);
        headerTable.addCell(cellNumero);
        doc.add(headerTable);
    }

    private void addDadosEmitente(Document doc, Romaneio romaneio) throws DocumentException {
        Font fontLabel = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, COR_CABECALHO);
        Font fontValue = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);

        PdfPCell header = new PdfPCell(new Phrase("DADOS DO EMITENTE",
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE)));
        header.setBackgroundColor(COR_CABECALHO);
        header.setPadding(5);
        header.setBorder(Rectangle.NO_BORDER);
        table.addCell(header);

        PdfPCell cell = new PdfPCell();
        cell.setPadding(6);
        cell.setBorderColor(new Color(200, 200, 200));
        cell.addElement(new Paragraph(romaneio.getEmitenteRazaoSocial(),
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.BLACK)));
        cell.addElement(new Paragraph("CNPJ: " + romaneio.getEmitenteCnpj(), fontLabel));
        cell.addElement(new Paragraph(romaneio.getEmitenteEndereco(), fontValue));
        table.addCell(cell);

        doc.add(table);
    }

    private void addDadosDestinatario(Document doc, Romaneio romaneio) throws DocumentException {
        Font fontLabel = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, COR_CABECALHO);
        Font fontValue = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);

        PdfPCell header = new PdfPCell(new Phrase("DESTINATÁRIO",
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE)));
        header.setBackgroundColor(COR_CABECALHO);
        header.setPadding(5);
        header.setBorder(Rectangle.NO_BORDER);
        table.addCell(header);

        PdfPCell cell = new PdfPCell();
        cell.setPadding(6);
        cell.setBorderColor(new Color(200, 200, 200));
        cell.addElement(new Paragraph(romaneio.getDestinatarioNome(),
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.BLACK)));
        if (Texto.vazioParaNulo(romaneio.getDestinatarioCnpjCpf()) != null) {
            cell.addElement(new Paragraph("CNPJ/CPF: " + romaneio.getDestinatarioCnpjCpf(), fontLabel));
        }
        if (romaneio.getDestinatarioEndereco() != null) {
            cell.addElement(new Paragraph(romaneio.getDestinatarioEndereco(), fontValue));
        }
        table.addCell(cell);

        doc.add(table);
    }

    private void addTabelaItens(Document doc, Romaneio romaneio) throws DocumentException {
        Font fontColHeader = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
        Font fontCell = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

        PdfPTable secHeader = new PdfPTable(1);
        secHeader.setWidthPercentage(100);
        PdfPCell h = new PdfPCell(new Phrase("ITENS", fontColHeader));
        h.setBackgroundColor(COR_CABECALHO);
        h.setPadding(5);
        h.setBorder(Rectangle.NO_BORDER);
        secHeader.addCell(h);
        doc.add(secHeader);

        PdfPTable table = new PdfPTable(5);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{40, 10, 10, 20, 20});

        addHeaderCell(table, "DESCRIÇÃO", fontColHeader, Element.ALIGN_LEFT);
        addHeaderCell(table, "QTD", fontColHeader, Element.ALIGN_CENTER);
        addHeaderCell(table, "UN", fontColHeader, Element.ALIGN_CENTER);
        addHeaderCell(table, "PREÇO UNIT.", fontColHeader, Element.ALIGN_RIGHT);
        addHeaderCell(table, "TOTAL", fontColHeader, Element.ALIGN_RIGHT);

        boolean par = false;
        for (RomaneioItem item : romaneio.getItens()) {
            Color bg = par ? COR_LINHA_PAR : Color.WHITE;
            addDataCell(table, item.getDescricao(), fontCell, Element.ALIGN_LEFT, bg);
            addDataCell(table, formatNum(item.getQuantidade(), 0, 3), fontCell, Element.ALIGN_CENTER, bg);
            addDataCell(table, item.getUnidadeMedida(), fontCell, Element.ALIGN_CENTER, bg);
            addDataCell(table, "R$ " + formatNum(item.getPrecoUnitario(), 2, 4), fontCell, Element.ALIGN_RIGHT, bg);
            addDataCell(table, "R$ " + formatNum(item.getValorTotal(), 2, 2), fontCell, Element.ALIGN_RIGHT, bg);
            par = !par;
        }

        doc.add(table);

        PdfPTable totalTable = new PdfPTable(2);
        totalTable.setWidthPercentage(100);
        totalTable.setWidths(new float[]{60, 40});

        PdfPCell emptyCell = new PdfPCell(new Phrase(""));
        emptyCell.setBorder(Rectangle.NO_BORDER);
        totalTable.addCell(emptyCell);

        Font fontTotal = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.WHITE);
        PdfPCell totalCell = new PdfPCell(
                new Phrase("VALOR TOTAL: R$ " + formatNum(romaneio.getValorTotal(), 2, 2), fontTotal));
        totalCell.setBackgroundColor(COR_CABECALHO);
        totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        totalCell.setPadding(8);
        totalCell.setBorder(Rectangle.NO_BORDER);
        totalTable.addCell(totalCell);

        doc.add(totalTable);
    }

    private void addRodape(Document doc, Romaneio romaneio) throws DocumentException {
        if (romaneio.getObservacao() != null && !romaneio.getObservacao().isBlank()) {
            Font fontLabel = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, COR_CABECALHO);
            Font fontValue = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            PdfPTable table = new PdfPTable(1);
            table.setWidthPercentage(100);

            PdfPCell header = new PdfPCell(new Phrase("OBSERVAÇÕES",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE)));
            header.setBackgroundColor(COR_CABECALHO);
            header.setPadding(5);
            header.setBorder(Rectangle.NO_BORDER);
            table.addCell(header);

            PdfPCell cell = new PdfPCell(new Phrase(romaneio.getObservacao(), fontValue));
            cell.setPadding(6);
            table.addCell(cell);

            doc.add(table);
        }

        Font fontRodape = FontFactory.getFont(FontFactory.HELVETICA, 7, new Color(120, 120, 120));
        Paragraph rodape = new Paragraph(
                "\nDocumento interno, sem valor fiscal.\n" +
                "Emitido em: " + romaneio.getDataEmissao().format(FMT_DATA),
                fontRodape);
        rodape.setAlignment(Element.ALIGN_CENTER);
        doc.add(rodape);
    }

    private void addHeaderCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(50, 90, 150));
        cell.setPadding(6);
        cell.setHorizontalAlignment(align);
        cell.setBorderColor(Color.WHITE);
        table.addCell(cell);
    }

    private void addDataCell(PdfPTable table, String text, Font font, int align, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setPadding(5);
        cell.setHorizontalAlignment(align);
        cell.setBorderColor(new Color(200, 200, 200));
        table.addCell(cell);
    }

    private String formatNum(BigDecimal valor, int minimoCasas, int maximoCasas) {
        NumberFormat formato = NumberFormat.getNumberInstance(Locale.of("pt", "BR"));
        formato.setMinimumFractionDigits(minimoCasas);
        formato.setMaximumFractionDigits(maximoCasas);
        return formato.format(valor);
    }
}
