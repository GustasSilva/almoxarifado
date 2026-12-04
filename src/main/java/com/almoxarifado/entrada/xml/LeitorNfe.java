package com.almoxarifado.entrada.xml;

import com.almoxarifado.shared.documento.ChaveAcesso;
import com.almoxarifado.shared.documento.Documento;
import com.almoxarifado.shared.endereco.Endereco;
import com.almoxarifado.shared.exception.BusinessException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lê o XML autorizado da NF-e (nfeProc) que o fornecedor manda. Recusa o que não serve de entrada:
 * nota sem protocolo, de homologação, NFC-e, devolução e chave com dígito errado.
 */
public final class LeitorNfe {

    private static final String NS = "http://www.portalfiscal.inf.br/nfe";
    /** 100: autorizada. 150: autorizada fora do prazo. */
    private static final Set<String> AUTORIZADA = Set.of("100", "150");

    private LeitorNfe() {}

    public static NfeLida ler(byte[] conteudo) {
        Element raiz = abrir(conteudo).getDocumentElement();
        if (!NS.equals(raiz.getNamespaceURI())) {
            throw new BusinessException("O arquivo não é o XML de uma NF-e.");
        }
        if ("NFe".equals(raiz.getLocalName())) {
            throw new BusinessException("Este XML não tem o protocolo de autorização. Peça ao fornecedor o XML autorizado da nota.");
        }
        if (!"nfeProc".equals(raiz.getLocalName())) {
            throw new BusinessException("O arquivo não é o XML de uma NF-e.");
        }

        Element infNFe = obrigatorio(raiz, "infNFe");
        Element ide = obrigatorio(infNFe, "ide");
        Element infProt = filho(raiz, "infProt");
        if (infProt == null) {
            throw new BusinessException("Este XML não tem o protocolo de autorização. Peça ao fornecedor o XML autorizado da nota.");
        }
        if (!AUTORIZADA.contains(texto(infProt, "cStat"))) {
            throw new BusinessException("A nota não está autorizada pela SEFAZ (situação %s: %s)."
                    .formatted(texto(infProt, "cStat"), texto(infProt, "xMotivo")));
        }
        if (!"1".equals(texto(infProt, "tpAmb")) || !"1".equals(texto(ide, "tpAmb"))) {
            throw new BusinessException("Esta nota é de homologação (teste) e não tem valor fiscal.");
        }
        if (!"55".equals(texto(ide, "mod"))) {
            throw new BusinessException("Só a NF-e (modelo 55) entra pelo XML. NFC-e é nota de consumidor final.");
        }
        if (!"1".equals(texto(ide, "tpNF"))) {
            throw new BusinessException("Esta é uma nota de entrada do próprio fornecedor, não uma venda para a loja.");
        }
        if (!"1".equals(texto(ide, "finNFe"))) {
            throw new BusinessException("Só nota normal entra pelo XML. Complementar, ajuste e devolução vão pela movimentação.");
        }

        String chave = chave(infNFe, infProt);

        Element emit = obrigatorio(infNFe, "emit");
        String cnpjEmitente = Documento.normalizar(texto(emit, "CNPJ"));
        if (cnpjEmitente == null) {
            throw new BusinessException("O emitente da nota não tem CNPJ.");
        }
        Element dest = obrigatorio(infNFe, "dest");
        Element icmsTot = obrigatorio(infNFe, "ICMSTot");

        return new NfeLida(
                chave,
                inteiro(ide, "nNF"),
                inteiro(ide, "serie"),
                dataEmissao(ide),
                emitente(emit, cnpjEmitente),
                Documento.normalizar(texto(dest, "CNPJ")),
                decimal(icmsTot, "vProd"),
                decimal(icmsTot, "vNF"),
                itens(infNFe),
                duplicatas(infNFe));
    }

    private static Document abrir(byte[] conteudo) {
        try {
            var fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            // XML de fora: sem DOCTYPE, sem entidade externa (XXE)
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            fabrica.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            fabrica.setXIncludeAware(false);
            fabrica.setExpandEntityReferences(false);
            var builder = fabrica.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new ByteArrayInputStream(conteudo));
        } catch (Exception e) {
            throw new BusinessException("Não foi possível ler o arquivo. Confira se é o XML da nota.");
        }
    }

    /** A chave aparece no Id da nota e no protocolo; as duas têm de bater e o dígito verificador tem de fechar. */
    private static String chave(Element infNFe, Element infProt) {
        String id = infNFe.getAttribute("Id");
        String chave = id.startsWith("NFe") ? id.substring(3) : "";
        if (!ChaveAcesso.valida(chave) || !chave.equals(texto(infProt, "chNFe"))) {
            throw new BusinessException("A chave de acesso da nota é inválida.");
        }
        return chave;
    }

    private static LocalDate dataEmissao(Element ide) {
        try {
            return OffsetDateTime.parse(obrigatorioTexto(ide, "dhEmi")).toLocalDate();
        } catch (DateTimeParseException e) {
            throw new BusinessException("Data de emissão da nota inválida.");
        }
    }

    private static NfeLida.Emitente emitente(Element emit, String cnpj) {
        Element ender = filho(emit, "enderEmit");
        Endereco endereco = ender == null ? null : new Endereco(
                Documento.normalizar(texto(ender, "CEP")),
                limitar(texto(ender, "xLgr"), 60),
                limitar(texto(ender, "nro"), 10),
                limitar(texto(ender, "xCpl"), 60),
                limitar(texto(ender, "xBairro"), 60),
                limitar(texto(ender, "xMun"), 60),
                texto(ender, "cMun"),
                texto(ender, "UF"));
        String ie = Documento.normalizar(texto(emit, "IE"));
        return new NfeLida.Emitente(
                cnpj,
                limitar(obrigatorioTexto(emit, "xNome"), 150),
                ie == null || ie.length() > 14 ? null : ie,
                ender == null ? null : limitar(texto(ender, "fone"), 20),
                endereco);
    }

    private static List<NfeLida.Item> itens(Element infNFe) {
        NodeList dets = infNFe.getElementsByTagNameNS(NS, "det");
        if (dets.getLength() == 0) {
            throw new BusinessException("A nota não tem itens.");
        }
        List<NfeLida.Item> itens = new ArrayList<>();
        for (int i = 0; i < dets.getLength(); i++) {
            Element det = (Element) dets.item(i);
            Element prod = obrigatorio(det, "prod");
            Element imposto = filho(det, "imposto");

            BigDecimal valorProdutos = decimal(prod, "vProd");
            BigDecimal custo = valorProdutos
                    .add(opcional(prod, "vFrete"))
                    .add(opcional(prod, "vSeg"))
                    .add(opcional(prod, "vOutro"))
                    .subtract(opcional(prod, "vDesc"));
            if (imposto != null) {
                custo = custo.add(soma(imposto, "vIPI")).add(soma(imposto, "vICMSST")).add(soma(imposto, "vFCPST"));
            }
            String origem = imposto == null ? null : texto(imposto, "orig");

            itens.add(new NfeLida.Item(
                    numeroItem(det),
                    limitar(obrigatorioTexto(prod, "cProd"), 60),
                    limitar(obrigatorioTexto(prod, "xProd"), 120),
                    digitos(texto(prod, "NCM"), 8),
                    digitos(texto(prod, "CEST"), 7),
                    gtin(texto(prod, "cEAN")),
                    obrigatorioTexto(prod, "CFOP"),
                    origem != null && origem.matches("[0-8]") ? Integer.valueOf(origem) : null,
                    limitar(obrigatorioTexto(prod, "uCom").toUpperCase(Locale.ROOT), 6),
                    decimal(prod, "qCom"),
                    decimal(prod, "vUnCom"),
                    valorProdutos,
                    custo));
        }
        return itens;
    }

    private static List<NfeLida.Duplicata> duplicatas(Element infNFe) {
        Element cobr = filho(infNFe, "cobr");
        if (cobr == null) return List.of();
        NodeList dups = cobr.getElementsByTagNameNS(NS, "dup");
        List<NfeLida.Duplicata> lista = new ArrayList<>();
        for (int i = 0; i < dups.getLength(); i++) {
            Element dup = (Element) dups.item(i);
            LocalDate vencimento;
            try {
                vencimento = LocalDate.parse(obrigatorioTexto(dup, "dVenc"));
            } catch (DateTimeParseException e) {
                throw new BusinessException("Vencimento de duplicata inválido no XML.");
            }
            lista.add(new NfeLida.Duplicata(limitar(texto(dup, "nDup"), 60), vencimento, decimal(dup, "vDup")));
        }
        return lista;
    }

    private static int numeroItem(Element det) {
        try {
            return Integer.parseInt(det.getAttribute("nItem"));
        } catch (NumberFormatException e) {
            throw new BusinessException("Item sem número (nItem) no XML.");
        }
    }

    private static String gtin(String valor) {
        return valor != null && valor.matches("\\d{8}|\\d{12,14}") ? valor : null;
    }

    private static String digitos(String valor, int tamanho) {
        return valor != null && valor.matches("\\d{" + tamanho + "}") ? valor : null;
    }

    private static String limitar(String valor, int tamanho) {
        return valor == null || valor.length() <= tamanho ? valor : valor.substring(0, tamanho);
    }

    // ---- leitura dos campos, sempre dentro do elemento informado ----

    private static Element filho(Element pai, String nome) {
        NodeList lista = pai.getElementsByTagNameNS(NS, nome);
        return lista.getLength() == 0 ? null : (Element) lista.item(0);
    }

    private static Element obrigatorio(Element pai, String nome) {
        Element e = filho(pai, nome);
        if (e == null) throw new BusinessException("XML incompleto: falta o grupo " + nome + ".");
        return e;
    }

    private static String texto(Element pai, String nome) {
        Element e = filho(pai, nome);
        if (e == null) return null;
        String t = e.getTextContent().trim();
        return t.isEmpty() ? null : t;
    }

    private static String obrigatorioTexto(Element pai, String nome) {
        String t = texto(pai, nome);
        if (t == null) throw new BusinessException("XML incompleto: falta o campo " + nome + ".");
        return t;
    }

    private static int inteiro(Element pai, String nome) {
        try {
            return Integer.parseInt(obrigatorioTexto(pai, nome));
        } catch (NumberFormatException e) {
            throw new BusinessException("Campo " + nome + " inválido no XML.");
        }
    }

    private static BigDecimal decimal(Element pai, String nome) {
        try {
            return new BigDecimal(obrigatorioTexto(pai, nome));
        } catch (NumberFormatException e) {
            throw new BusinessException("Campo " + nome + " inválido no XML.");
        }
    }

    private static BigDecimal opcional(Element pai, String nome) {
        return texto(pai, nome) == null ? BigDecimal.ZERO : decimal(pai, nome);
    }

    /** Soma todas as ocorrências: o ICMS ST pode vir em grupos diferentes (ICMS10, ICMS70, ICMSSN201...). */
    private static BigDecimal soma(Element pai, String nome) {
        NodeList lista = pai.getElementsByTagNameNS(NS, nome);
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < lista.getLength(); i++) {
            String t = lista.item(i).getTextContent().trim();
            if (!t.isEmpty()) {
                try {
                    total = total.add(new BigDecimal(t));
                } catch (NumberFormatException e) {
                    throw new BusinessException("Campo " + nome + " inválido no XML.");
                }
            }
        }
        return total;
    }
}
