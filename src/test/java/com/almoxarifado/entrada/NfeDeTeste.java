package com.almoxarifado.entrada;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Monta o XML de uma NF-e autorizada fictícia, com a chave e o dígito calculados. Nada aqui é dado real. */
class NfeDeTeste {

    static final String CNPJ_LOJA = "11222333000181";
    static final String CNPJ_FORNECEDOR = "11444777000161";

    String emitente = CNPJ_FORNECEDOR;
    String destinatario = CNPJ_LOJA;
    String emissao = "2027-03-10T09:30:00-03:00";
    int numero = 123;
    String cStat = "100";
    String tpAmb = "1";
    String mod = "55";
    String finNFe = "1";
    String tpNF = "1";
    boolean semProtocolo;
    boolean digitoErrado;
    String antesDaRaiz = "";

    private final List<String> dets = new ArrayList<>();
    private final List<String> dups = new ArrayList<>();
    private BigDecimal vProd = BigDecimal.ZERO;
    private BigDecimal vNF = BigDecimal.ZERO;

    NfeDeTeste item(String codigo, String descricao, String gtin, String unidade, String quantidade, String valorUnitario) {
        return item(codigo, descricao, gtin, unidade, quantidade, valorUnitario, "0", "0", "0", "0");
    }

    NfeDeTeste item(String codigo, String descricao, String gtin, String unidade, String quantidade,
                    String valorUnitario, String frete, String desconto, String ipi, String st) {
        var valor = new BigDecimal(quantidade).multiply(new BigDecimal(valorUnitario)).setScale(2, RoundingMode.HALF_UP);
        vProd = vProd.add(valor);
        vNF = vNF.add(valor).add(new BigDecimal(frete)).subtract(new BigDecimal(desconto))
                .add(new BigDecimal(ipi)).add(new BigDecimal(st));
        String opcionais = (new BigDecimal(frete).signum() > 0 ? "<vFrete>" + frete + "</vFrete>" : "")
                + (new BigDecimal(desconto).signum() > 0 ? "<vDesc>" + desconto + "</vDesc>" : "");
        dets.add("""
                <det nItem="{n}"><prod><cProd>{codigo}</cProd><cEAN>{gtin}</cEAN><xProd>{descricao}</xProd>\
                <NCM>73181500</NCM><CEST>1001500</CEST><CFOP>5102</CFOP><uCom>{unidade}</uCom><qCom>{qtd}</qCom>\
                <vUnCom>{vun}</vUnCom><vProd>{vprod}</vProd><cEANTrib>{gtin}</cEANTrib><uTrib>{unidade}</uTrib>\
                <qTrib>{qtd}</qTrib><vUnTrib>{vun}</vUnTrib>{opcionais}<indTot>1</indTot></prod>\
                <imposto><ICMS><ICMS10><orig>0</orig><CST>10</CST><vICMSST>{st}</vICMSST></ICMS10></ICMS>\
                <IPI><cEnq>999</cEnq><IPITrib><CST>50</CST><vIPI>{ipi}</vIPI></IPITrib></IPI></imposto></det>
                """
                .replace("{n}", String.valueOf(dets.size() + 1))
                .replace("{codigo}", codigo)
                .replace("{gtin}", gtin == null ? "SEM GTIN" : gtin)
                .replace("{descricao}", descricao)
                .replace("{unidade}", unidade)
                .replace("{qtd}", quantidade)
                .replace("{vun}", valorUnitario)
                .replace("{vprod}", valor.toPlainString())
                .replace("{opcionais}", opcionais)
                .replace("{st}", st)
                .replace("{ipi}", ipi));
        return this;
    }

    NfeDeTeste duplicata(String numero, String vencimento, String valor) {
        dups.add("<dup><nDup>%s</nDup><dVenc>%s</dVenc><vDup>%s</vDup></dup>".formatted(numero, vencimento, valor));
        return this;
    }

    String chave() {
        String aamm = emissao.substring(2, 4) + emissao.substring(5, 7);
        String base = "52" + aamm + emitente + mod + "001" + "%09d".formatted(numero) + "1" + "12345678";
        int soma = 0;
        int peso = 2;
        for (int i = base.length() - 1; i >= 0; i--) {
            soma += (base.charAt(i) - '0') * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = soma % 11;
        int dv = resto < 2 ? 0 : 11 - resto;
        if (digitoErrado) dv = (dv + 1) % 10;
        return base + dv;
    }

    String xml() {
        String chave = chave();
        String nfe = """
                <NFe xmlns="http://www.portalfiscal.inf.br/nfe"><infNFe Id="NFe{chave}" versao="4.00">\
                <ide><cUF>52</cUF><cNF>12345678</cNF><natOp>Venda de mercadoria</natOp><mod>{mod}</mod><serie>1</serie>\
                <nNF>{numero}</nNF><dhEmi>{emissao}</dhEmi><tpNF>{tpNF}</tpNF><idDest>1</idDest><cMunFG>5208707</cMunFG>\
                <tpImp>1</tpImp><tpEmis>1</tpEmis><cDV>{dv}</cDV><tpAmb>{tpAmb}</tpAmb><finNFe>{finNFe}</finNFe>\
                <indFinal>0</indFinal><indPres>0</indPres><procEmi>0</procEmi><verProc>teste</verProc></ide>\
                <emit><CNPJ>{emitente}</CNPJ><xNome>Distribuidora Exemplo Ltda</xNome><enderEmit>\
                <xLgr>Rua das Ferragens</xLgr><nro>100</nro><xBairro>Setor Industrial</xBairro><cMun>5208707</cMun>\
                <xMun>Goiania</xMun><UF>GO</UF><CEP>74000000</CEP><cPais>1058</cPais><xPais>BRASIL</xPais>\
                <fone>6200000000</fone></enderEmit><IE>101234567</IE><CRT>3</CRT></emit>\
                <dest><CNPJ>{destinatario}</CNPJ><xNome>Loja Teste</xNome><indIEDest>9</indIEDest></dest>\
                {dets}<total><ICMSTot><vBC>0.00</vBC><vICMS>0.00</vICMS><vProd>{vProd}</vProd><vNF>{vNF}</vNF>\
                </ICMSTot></total><transp><modFrete>0</modFrete></transp>{cobr}</infNFe></NFe>"""
                .replace("{chave}", chave)
                .replace("{mod}", mod)
                .replace("{numero}", String.valueOf(numero))
                .replace("{emissao}", emissao)
                .replace("{tpNF}", tpNF)
                .replace("{dv}", chave.substring(43))
                .replace("{tpAmb}", tpAmb)
                .replace("{finNFe}", finNFe)
                .replace("{emitente}", emitente)
                .replace("{destinatario}", destinatario)
                .replace("{dets}", String.join("", dets))
                .replace("{cobr}", dups.isEmpty() ? "" : "<cobr>" + String.join("", dups) + "</cobr>")
                .replace("{vProd}", vProd.setScale(2).toPlainString())
                .replace("{vNF}", vNF.setScale(2).toPlainString());
        if (semProtocolo) {
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + antesDaRaiz + nfe;
        }
        return """
                <?xml version="1.0" encoding="UTF-8"?>{antes}<nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00">\
                {nfe}<protNFe versao="4.00"><infProt><tpAmb>{tpAmb}</tpAmb><verAplic>teste</verAplic>\
                <chNFe>{chave}</chNFe><dhRecbto>{emissao}</dhRecbto><nProt>152270000000001</nProt>\
                <cStat>{cStat}</cStat><xMotivo>Autorizado o uso da NF-e</xMotivo></infProt></protNFe></nfeProc>"""
                .replace("{antes}", antesDaRaiz)
                .replace("{nfe}", nfe)
                .replace("{tpAmb}", tpAmb)
                .replace("{chave}", chave)
                .replace("{emissao}", emissao)
                .replace("{cStat}", cStat);
    }

    byte[] bytes() {
        return xml().getBytes(StandardCharsets.UTF_8);
    }
}
