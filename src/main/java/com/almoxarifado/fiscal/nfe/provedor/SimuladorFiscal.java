package com.almoxarifado.fiscal.nfe.provedor;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.shared.documento.ChaveAcesso;
import com.lowagie.text.Document;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;

/**
 * Faz de conta que é a SEFAZ, para testar o fluxo sem conta na API. Notas sem valor fiscal.
 * Como a API de verdade, responde PROCESSANDO no envio e o resultado sai na consulta.
 * Destinatário com "REJEITAR" no nome é recusado, para testar a rejeição.
 */
public class SimuladorFiscal implements ProvedorFiscal {

    private final Map<String, DadosNfe> recebidas = new ConcurrentHashMap<>();
    private final Map<String, Integer> numeros = new ConcurrentHashMap<>();
    private final AtomicInteger ultimoNumero = new AtomicInteger();
    private final IntSupplier ultimoNumeroGravado;
    private final AtomicInteger cartas = new AtomicInteger();
    /** E-mails "enviados", para conferência nos testes. */
    public final List<String> emailsEnviados = new CopyOnWriteArrayList<>();

    /** O último número vem do banco: recomeçar do 1 a cada reinício repetiria a chave de uma nota já gravada. */
    public SimuladorFiscal(IntSupplier ultimoNumeroGravado) {
        this.ultimoNumeroGravado = ultimoNumeroGravado;
    }

    public String nome() {
        return "simulador";
    }

    public AmbienteFiscal ambiente() {
        return AmbienteFiscal.SIMULACAO;
    }

    public RetornoNfe emitir(DadosNfe dados) {
        if (dados.destinatario().nome().toUpperCase().contains("REJEITAR")) {
            return RetornoNfe.rejeitada("Rejeição simulada: destinatário marcado para recusa.");
        }
        recebidas.putIfAbsent(dados.referencia(), dados);
        return RetornoNfe.processando();
    }

    public RetornoNfe consultar(String referencia) {
        DadosNfe dados = recebidas.get(referencia);
        if (dados == null) {
            return RetornoNfe.rejeitada("O simulador foi reiniciado e perdeu esta nota. Emita de novo.");
        }
        int numero = numeros.computeIfAbsent(referencia, r -> ultimoNumero.updateAndGet(n -> Math.max(n, ultimoNumeroGravado.getAsInt()) + 1));
        return new RetornoNfe(RetornoNfe.Situacao.AUTORIZADA, chave(dados, numero), numero, 1,
                "100 - Autorizado o uso da NF-e (simulação)", "simulador/xml/" + referencia, "simulador/danfe/" + referencia);
    }

    public RetornoEvento cancelar(String referencia, String justificativa) {
        return new RetornoEvento("135 - Evento registrado (simulação)", 1, "simulador/cancelamento/" + referencia, null);
    }

    public RetornoEvento cartaCorrecao(String referencia, String correcao) {
        return new RetornoEvento("135 - Evento registrado (simulação)", cartas.incrementAndGet(),
                "simulador/cce/" + referencia, "simulador/cce-pdf/" + referencia);
    }

    public void enviarEmail(String referencia, List<String> emails) {
        emailsEnviados.addAll(emails);
    }

    public byte[] baixar(String caminho) {
        String[] partes = caminho.split("/", 3);
        String referencia = partes[2];
        DadosNfe dados = recebidas.get(referencia);
        String chave = dados == null ? "" : chave(dados, numeros.getOrDefault(referencia, 0));
        return switch (partes[1]) {
            case "xml" -> ("""
                    <?xml version="1.0" encoding="UTF-8"?>
                    <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00"><NFe><infNFe Id="NFe%s" versao="4.00">\
                    <!-- NF-e SIMULADA, sem valor fiscal --></infNFe></NFe><protNFe versao="4.00"><infProt><tpAmb>2</tpAmb>\
                    <chNFe>%s</chNFe><nProt>9%014d</nProt><cStat>100</cStat><xMotivo>Simulacao</xMotivo></infProt></protNFe></nfeProc>
                    """.formatted(chave, chave, numeros.getOrDefault(referencia, 0))).getBytes(StandardCharsets.UTF_8);
            case "cancelamento", "cce" -> "<procEventoNFe><!-- evento simulado --></procEventoNFe>".getBytes(StandardCharsets.UTF_8);
            default -> pdf("DOCUMENTO SIMULADO - SEM VALOR FISCAL", chave, dados);
        };
    }

    private static String chave(DadosNfe d, int numero) {
        String codigoMunicipio = d.emitente().endereco().codigoMunicipio();
        String uf = codigoMunicipio != null && codigoMunicipio.length() >= 2 ? codigoMunicipio.substring(0, 2) : "52";
        String aamm = "%02d%02d".formatted(d.dataEmissao().getYear() % 100, d.dataEmissao().getMonthValue());
        String base = uf + aamm + d.emitente().cnpj() + "55" + "001" + "%09d".formatted(numero) + "1" + "%08d".formatted(numero);
        return base + ChaveAcesso.digito(base);
    }

    private static byte[] pdf(String titulo, String chave, DadosNfe dados) {
        var saida = new ByteArrayOutputStream();
        var doc = new Document(PageSize.A4);
        PdfWriter.getInstance(doc, saida);
        doc.open();
        doc.add(new Paragraph(titulo, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
        doc.add(new Paragraph("Chave: " + chave));
        if (dados != null) {
            doc.add(new Paragraph("Destinatário: " + dados.destinatario().nome()));
            for (var item : dados.itens()) {
                doc.add(new Paragraph("%s  %s x %s".formatted(item.descricao(), item.quantidade().toPlainString(),
                        item.valorUnitario().toPlainString())));
            }
            doc.add(new Paragraph("Total: R$ " + dados.valorTotal().toPlainString()));
        }
        doc.close();
        return saida.toByteArray();
    }
}
