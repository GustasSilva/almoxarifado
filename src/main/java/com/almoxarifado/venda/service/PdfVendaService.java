package com.almoxarifado.venda.service;

import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.venda.entity.FormaPagamento;
import com.almoxarifado.venda.entity.StatusVenda;
import com.almoxarifado.venda.entity.Venda;
import com.almoxarifado.venda.entity.VendaItem;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/**
 * Orçamento para o cliente, ou romaneio de separação e entrega do pedido.
 * Documento interno, sem valor fiscal.
 */
@Service
public class PdfVendaService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color AZUL = new Color(30, 64, 120);
    private static final Color AZUL_CLARO = new Color(50, 90, 150);
    private static final Color LINHA_PAR = new Color(240, 245, 252);
    private static final Color BORDA = new Color(200, 200, 200);
    private static final Map<FormaPagamento, String> FORMAS = Map.of(
            FormaPagamento.DINHEIRO, "Dinheiro", FormaPagamento.PIX, "PIX",
            FormaPagamento.DEBITO, "Cartão de débito", FormaPagamento.CREDITO, "Cartão de crédito",
            FormaPagamento.PRAZO, "A prazo");

    public byte[] gerar(Venda venda, Empresa empresa) {
        boolean orcamento = venda.getStatus() == StatusVenda.ORCAMENTO;
        var saida = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 40, 40, 40, 40);
        PdfWriter.getInstance(doc, saida);
        doc.open();

        cabecalho(doc, venda, orcamento);
        bloco(doc, "LOJA", empresa.getNomeFantasia() != null ? empresa.getNomeFantasia() : empresa.getRazaoSocial(),
                "CNPJ " + Documento.formatar(empresa.getCnpj())
                        + (empresa.getTelefone() != null ? "   Telefone " + empresa.getTelefone() : ""),
                empresa.getEndereco() != null ? empresa.getEndereco().emUmaLinha() : null);
        cliente(doc, venda);
        itens(doc, venda, !orcamento);
        totais(doc, venda);
        condicoes(doc, venda, orcamento);
        if (!orcamento) {
            assinaturas(doc);
        }

        Paragraph rodape = new Paragraph("\nDocumento interno, sem valor fiscal.",
                FontFactory.getFont(FontFactory.HELVETICA, 7, new Color(120, 120, 120)));
        rodape.setAlignment(Element.ALIGN_CENTER);
        doc.add(rodape);
        doc.close();
        return saida.toByteArray();
    }

    private void cabecalho(Document doc, Venda venda, boolean orcamento) {
        PdfPTable tabela = new PdfPTable(2);
        tabela.setWidthPercentage(100);
        tabela.setWidths(new float[]{60, 40});
        tabela.setSpacingAfter(10);

        String titulo = orcamento ? "ORÇAMENTO" : "SEPARAÇÃO E ENTREGA";
        if (venda.getStatus() == StatusVenda.CANCELADA) titulo += " (CANCELADO)";
        PdfPCell esquerda = celulaAzul();
        esquerda.addElement(new Paragraph(titulo, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.WHITE)));
        tabela.addCell(esquerda);

        Font branca = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);
        PdfPCell direita = celulaAzul();
        direita.addElement(new Paragraph((orcamento ? "Orçamento" : "Pedido") + " nº " + venda.getNumero(),
                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Color.WHITE)));
        direita.addElement(new Paragraph("Emitido em " + venda.getCriadoEm().format(DATA_HORA), branca));
        if (orcamento && venda.getValidoAte() != null) {
            direita.addElement(new Paragraph("Válido até " + venda.getValidoAte().format(DATA), branca));
        }
        tabela.addCell(direita);
        doc.add(tabela);
    }

    private void cliente(Document doc, Venda venda) {
        var c = venda.getCliente();
        if (c == null) {
            bloco(doc, "CLIENTE", "Consumidor não identificado", null, null);
            return;
        }
        String documento = c.getCpfCnpj() == null ? null
                : (c.getCpfCnpj().length() == 14 ? "CNPJ " : "CPF ") + Documento.formatar(c.getCpfCnpj());
        String contato = c.getTelefone() == null ? documento
                : (documento == null ? "" : documento + "   ") + "Telefone " + c.getTelefone();
        bloco(doc, "CLIENTE", c.getNome(), contato, c.getEndereco() != null ? c.getEndereco().emUmaLinha() : null);
    }

    private void itens(Document doc, Venda venda, boolean separacao) {
        Font cabecalho = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
        Font texto = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
        PdfPTable tabela = new PdfPTable(separacao ? 7 : 6);
        tabela.setWidthPercentage(100);
        tabela.setWidths(separacao ? new float[]{12, 38, 10, 7, 13, 13, 7} : new float[]{12, 43, 10, 7, 14, 14});
        tabela.setHeaderRows(1);
        cabecalhoColuna(tabela, "CÓDIGO", cabecalho, Element.ALIGN_LEFT);
        cabecalhoColuna(tabela, "DESCRIÇÃO", cabecalho, Element.ALIGN_LEFT);
        cabecalhoColuna(tabela, "QTD", cabecalho, Element.ALIGN_RIGHT);
        cabecalhoColuna(tabela, "UN", cabecalho, Element.ALIGN_CENTER);
        cabecalhoColuna(tabela, "PREÇO UNIT.", cabecalho, Element.ALIGN_RIGHT);
        cabecalhoColuna(tabela, "TOTAL", cabecalho, Element.ALIGN_RIGHT);
        if (separacao) cabecalhoColuna(tabela, "OK", cabecalho, Element.ALIGN_CENTER);

        boolean par = false;
        for (VendaItem item : venda.getItens()) {
            Color fundo = par ? LINHA_PAR : Color.WHITE;
            var p = item.getProduto();
            celula(tabela, p.getCodigo(), texto, Element.ALIGN_LEFT, fundo);
            celula(tabela, p.getNome(), texto, Element.ALIGN_LEFT, fundo);
            celula(tabela, numero(item.getQuantidade(), 0, 3), texto, Element.ALIGN_RIGHT, fundo);
            celula(tabela, p.getUnidadeMedida().name(), texto, Element.ALIGN_CENTER, fundo);
            celula(tabela, "R$ " + numero(item.getPrecoUnitario(), 2, 4), texto, Element.ALIGN_RIGHT, fundo);
            celula(tabela, "R$ " + numero(item.getValorTotal(), 2, 2), texto, Element.ALIGN_RIGHT, fundo);
            if (separacao) celula(tabela, "[   ]", texto, Element.ALIGN_CENTER, fundo);
            par = !par;
        }
        doc.add(tabela);
    }

    private void totais(Document doc, Venda venda) {
        PdfPTable tabela = new PdfPTable(2);
        tabela.setWidthPercentage(45);
        tabela.setHorizontalAlignment(Element.ALIGN_RIGHT);
        tabela.setWidths(new float[]{55, 45});
        tabela.setSpacingAfter(10);
        Font rotulo = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
        if (venda.getDesconto().signum() > 0) {
            linhaTotal(tabela, "Subtotal", venda.getSubtotal(), rotulo, Color.WHITE);
            linhaTotal(tabela, "Desconto", venda.getDesconto().negate(), rotulo, Color.WHITE);
        }
        linhaTotal(tabela, "TOTAL", venda.getTotal(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.WHITE), AZUL);
        doc.add(tabela);
    }

    private void condicoes(Document doc, Venda venda, boolean orcamento) {
        String pagamento = FORMAS.get(venda.getFormaPagamento())
                + (venda.getPrazoDias() != null ? " em " + venda.getPrazoDias() + " dias" : "");
        String linhas = "Pagamento: " + pagamento;
        if (orcamento) {
            linhas += "\nPreços sujeitos a alteração após a validade. A disponibilidade se confirma no pedido.";
        }
        bloco(doc, "CONDIÇÕES", null, linhas, venda.getObservacao() == null ? null : "Observação: " + venda.getObservacao());
    }

    private void assinaturas(Document doc) {
        PdfPTable tabela = new PdfPTable(2);
        tabela.setWidthPercentage(100);
        Font texto = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);
        for (String rotulo : new String[]{"Separado por", "Recebido por (nome, documento e data)"}) {
            PdfPCell cell = new PdfPCell();
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPaddingTop(28);
            cell.setPaddingRight(16);
            cell.addElement(new Paragraph("_____________________________________________", texto));
            cell.addElement(new Paragraph(rotulo, texto));
            tabela.addCell(cell);
        }
        doc.add(tabela);
    }

    // ---- peças ----

    private void bloco(Document doc, String titulo, String destaque, String linha1, String linha2) {
        PdfPTable tabela = new PdfPTable(1);
        tabela.setWidthPercentage(100);
        tabela.setSpacingAfter(10);
        PdfPCell cab = new PdfPCell(new Phrase(titulo, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE)));
        cab.setBackgroundColor(AZUL);
        cab.setPadding(4);
        cab.setBorder(Rectangle.NO_BORDER);
        tabela.addCell(cab);
        PdfPCell corpo = new PdfPCell();
        corpo.setPadding(6);
        corpo.setBorderColor(BORDA);
        if (destaque != null) corpo.addElement(new Paragraph(destaque, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.BLACK)));
        Font normal = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
        if (linha1 != null && !linha1.isBlank()) corpo.addElement(new Paragraph(linha1, normal));
        if (linha2 != null && !linha2.isBlank()) corpo.addElement(new Paragraph(linha2, normal));
        tabela.addCell(corpo);
        doc.add(tabela);
    }

    private static PdfPCell celulaAzul() {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(8);
        cell.setBackgroundColor(AZUL);
        return cell;
    }

    private static void cabecalhoColuna(PdfPTable tabela, String texto, Font fonte, int alinhamento) {
        PdfPCell cell = new PdfPCell(new Phrase(texto, fonte));
        cell.setBackgroundColor(AZUL_CLARO);
        cell.setPadding(5);
        cell.setHorizontalAlignment(alinhamento);
        cell.setBorderColor(Color.WHITE);
        tabela.addCell(cell);
    }

    private static void celula(PdfPTable tabela, String texto, Font fonte, int alinhamento, Color fundo) {
        PdfPCell cell = new PdfPCell(new Phrase(texto, fonte));
        cell.setBackgroundColor(fundo);
        cell.setPadding(4);
        cell.setHorizontalAlignment(alinhamento);
        cell.setBorderColor(BORDA);
        tabela.addCell(cell);
    }

    private static void linhaTotal(PdfPTable tabela, String rotulo, BigDecimal valor, Font fonte, Color fundo) {
        for (String texto : new String[]{rotulo, "R$ " + numero(valor, 2, 2)}) {
            PdfPCell cell = new PdfPCell(new Phrase(texto, fonte));
            cell.setBackgroundColor(fundo);
            cell.setPadding(5);
            cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            cell.setBorder(Rectangle.NO_BORDER);
            tabela.addCell(cell);
        }
    }

    private static String numero(BigDecimal valor, int minimo, int maximo) {
        NumberFormat formato = NumberFormat.getNumberInstance(Locale.of("pt", "BR"));
        formato.setMinimumFractionDigits(minimo);
        formato.setMaximumFractionDigits(maximo);
        return formato.format(valor);
    }
}
