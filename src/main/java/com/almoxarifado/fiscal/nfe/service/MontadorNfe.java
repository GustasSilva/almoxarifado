package com.almoxarifado.fiscal.nfe.service;

import com.almoxarifado.cliente.entity.Cliente;
import com.almoxarifado.cliente.entity.IndicadorIe;
import com.almoxarifado.empresa.entity.Empresa;
import com.almoxarifado.empresa.service.EmpresaService;
import com.almoxarifado.fiscal.entity.Destino;
import com.almoxarifado.fiscal.entity.ModeloDocumento;
import com.almoxarifado.fiscal.entity.OperacaoFiscal;
import com.almoxarifado.fiscal.entity.RegraFiscal;
import com.almoxarifado.fiscal.nfe.provedor.DadosNfe;
import com.almoxarifado.fiscal.service.RegraFiscalService;
import com.almoxarifado.produto.entity.Produto;
import com.almoxarifado.shared.endereco.Endereco;
import com.almoxarifado.shared.exception.BusinessException;
import com.almoxarifado.venda.entity.Venda;
import com.almoxarifado.venda.entity.VendaItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Monta a NF-e a partir da venda. Confere antes de enviar o que a SEFAZ recusaria por falta de cadastro,
 * e diz tudo o que falta de uma vez.
 */
@Component
@RequiredArgsConstructor
public class MontadorNfe {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final EmpresaService empresaService;
    private final RegraFiscalService regraFiscalService;

    /** NF-e de saída da venda inteira, com o desconto rateado entre os itens. */
    public DadosNfe venda(Venda venda, String referencia) {
        Empresa empresa = empresaService.emitente();
        Cliente cliente = venda.getCliente();
        conferir(empresa, cliente, venda.getItens().stream().map(VendaItem::getProduto).toList());
        Destino destino = destino(empresa, cliente);

        Map<VendaItem, BigDecimal> descontos = ratear(venda);
        List<DadosNfe.Item> itens = new ArrayList<>();
        int numero = 1;
        for (VendaItem item : venda.getItens()) {
            RegraFiscal regra = regra(empresa, OperacaoFiscal.VENDA, destino, item.getProduto());
            itens.add(item(numero++, item.getProduto(), regra, item.getQuantidade(), item.getPrecoUnitario(),
                    item.getValorTotal(), descontos.get(item)));
        }
        return new DadosNfe(referencia, "Venda de mercadoria", 1, 1, OffsetDateTime.now(FUSO),
                emitente(empresa), destinatario(cliente), destino == Destino.INTERNA ? 1 : 2, 1, 1, 9,
                itens, List.of(pagamento(venda)), List.of(),
                venda.getSubtotal(), venda.getDesconto(), venda.getTotal(),
                "Pedido nº " + venda.getNumero() + ".");
    }

    /** NF-e de entrada do que o cliente devolveu, referenciando a nota da venda. */
    public DadosNfe devolucao(Venda venda, Map<Long, BigDecimal> devolvidos, String referencia) {
        Empresa empresa = empresaService.emitente();
        Cliente cliente = venda.getCliente();
        conferir(empresa, cliente, venda.getItens().stream()
                .filter(i -> devolvidos.containsKey(i.getId())).map(VendaItem::getProduto).toList());
        Destino destino = destino(empresa, cliente);

        Map<VendaItem, BigDecimal> descontos = ratear(venda);
        List<DadosNfe.Item> itens = new ArrayList<>();
        BigDecimal bruto = BigDecimal.ZERO;
        BigDecimal desconto = BigDecimal.ZERO;
        int numero = 1;
        for (VendaItem item : venda.getItens()) {
            BigDecimal quantidade = devolvidos.get(item.getId());
            if (quantidade == null) continue;
            BigDecimal valorBruto = quantidade.multiply(item.getPrecoUnitario()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal descontoItem = descontos.get(item).multiply(quantidade)
                    .divide(item.getQuantidade(), 2, RoundingMode.HALF_UP);
            RegraFiscal regra = regra(empresa, OperacaoFiscal.DEVOLUCAO_VENDA, destino, item.getProduto());
            itens.add(item(numero++, item.getProduto(), regra, quantidade, item.getPrecoUnitario(), valorBruto, descontoItem));
            bruto = bruto.add(valorBruto);
            desconto = desconto.add(descontoItem);
        }
        BigDecimal total = bruto.subtract(desconto);
        // Devolução não tem pagamento: tPag 90
        var semPagamento = new DadosNfe.Pagamento(0, "90", null, BigDecimal.ZERO, null);
        return new DadosNfe(referencia, "Devolução de venda", 0, 4, OffsetDateTime.now(FUSO),
                emitente(empresa), destinatario(cliente), destino == Destino.INTERNA ? 1 : 2, 1, 1, 9,
                itens, List.of(semPagamento), List.of(venda.getChaveNota()), bruto, desconto, total,
                "Devolução referente à NF-e " + venda.getChaveNota() + " (pedido nº " + venda.getNumero() + ").");
    }

    // ---- conferência ----

    private void conferir(Empresa empresa, Cliente cliente, List<Produto> produtos) {
        List<String> falta = new ArrayList<>();
        if (empresa.getInscricaoEstadual() == null || empresa.getInscricaoEstadual().isBlank()) {
            falta.add("a inscrição estadual da empresa");
        }
        faltaNoEndereco("da empresa", empresa.getEndereco(), falta);
        if (cliente == null) {
            throw new BusinessException("NF-e precisa de destinatário: escolha o cliente no pedido.");
        }
        if (cliente.getCpfCnpj() == null) {
            falta.add("o CPF ou CNPJ do cliente");
        }
        if (cliente.getIndicadorIe() == IndicadorIe.CONTRIBUINTE
                && (cliente.getInscricaoEstadual() == null || cliente.getInscricaoEstadual().isBlank())) {
            falta.add("a inscrição estadual do cliente (ele está como contribuinte)");
        }
        faltaNoEndereco("do cliente", cliente.getEndereco(), falta);
        List<String> semNcm = produtos.stream().distinct()
                .filter(p -> p.getNcm() == null || p.getNcm().isBlank())
                .map(Produto::getCodigo).toList();
        if (!semNcm.isEmpty()) {
            falta.add("o NCM de " + String.join(", ", semNcm));
        }
        if (!falta.isEmpty()) {
            throw new BusinessException("Para emitir a NF-e, complete " + String.join("; ", falta) + ".");
        }
    }

    private static void faltaNoEndereco(String dono, Endereco e, List<String> falta) {
        if (e == null) {
            falta.add("o endereço " + dono);
            return;
        }
        List<String> campos = new ArrayList<>();
        if (vazio(e.getCep())) campos.add("CEP");
        if (vazio(e.getLogradouro())) campos.add("logradouro");
        if (vazio(e.getNumero())) campos.add("número");
        if (vazio(e.getBairro())) campos.add("bairro");
        if (vazio(e.getMunicipio())) campos.add("município");
        if (vazio(e.getCodigoMunicipio())) campos.add("código IBGE do município");
        if (vazio(e.getUf())) campos.add("UF");
        if (!campos.isEmpty()) {
            falta.add("o endereço " + dono + " (" + String.join(", ", campos) + ")");
        }
    }

    // ---- partes da nota ----

    private RegraFiscal regra(Empresa empresa, OperacaoFiscal operacao, Destino destino, Produto produto) {
        return regraFiscalService.resolver(empresa.getRegime(), operacao, destino, ModeloDocumento.NFE,
                Boolean.TRUE.equals(produto.getSujeitoSt()));
    }

    private static DadosNfe.Item item(int numero, Produto p, RegraFiscal regra, BigDecimal quantidade,
                                      BigDecimal valorUnitario, BigDecimal valorBruto, BigDecimal desconto) {
        return new DadosNfe.Item(numero, p.getCodigo(), p.getNome(), p.getNcm(), p.getCest(), p.getGtin(),
                regra.getCfop(), p.getUnidadeMedida().name(), quantidade, valorUnitario, valorBruto, desconto,
                p.getOrigem() == null ? 0 : p.getOrigem(), regra.getCsosn(), regra.getCstPisCofins());
    }

    /** Desconto da venda dividido pelo valor de cada item; o arredondamento que sobra fica no último. */
    static Map<VendaItem, BigDecimal> ratear(Venda venda) {
        Map<VendaItem, BigDecimal> parte = new LinkedHashMap<>();
        BigDecimal restante = venda.getDesconto();
        List<VendaItem> itens = venda.getItens();
        for (int i = 0; i < itens.size(); i++) {
            VendaItem item = itens.get(i);
            BigDecimal valor = i == itens.size() - 1 || venda.getSubtotal().signum() == 0
                    ? restante
                    : venda.getDesconto().multiply(item.getValorTotal()).divide(venda.getSubtotal(), 2, RoundingMode.HALF_UP);
            valor = valor.min(restante).max(BigDecimal.ZERO);
            parte.put(item, valor);
            restante = restante.subtract(valor);
        }
        return parte;
    }

    private static DadosNfe.Pagamento pagamento(Venda venda) {
        return switch (venda.getFormaPagamento()) {
            case DINHEIRO -> new DadosNfe.Pagamento(0, "01", null, venda.getTotal(), null);
            case CREDITO -> new DadosNfe.Pagamento(0, "03", null, venda.getTotal(), 2);
            case DEBITO -> new DadosNfe.Pagamento(0, "04", null, venda.getTotal(), 2);
            // Chave ou QR Code fixo da loja: PIX estático
            case PIX -> new DadosNfe.Pagamento(0, "20", null, venda.getTotal(), null);
            case PRAZO -> new DadosNfe.Pagamento(1, "99", "A prazo em " + venda.getPrazoDias() + " dias", venda.getTotal(), null);
        };
    }

    private static DadosNfe.Emitente emitente(Empresa e) {
        return new DadosNfe.Emitente(e.getCnpj(), e.getRazaoSocial(), e.getNomeFantasia(), digitos(e.getInscricaoEstadual()),
                e.getRegime().getCrt(), endereco(e.getEndereco()), digitos(e.getTelefone()));
    }

    private static DadosNfe.Destinatario destinatario(Cliente c) {
        return new DadosNfe.Destinatario(c.getNome(), c.getCpfCnpj(), digitos(c.getInscricaoEstadual()),
                c.getIndicadorIe().getCodigo(), endereco(c.getEndereco()), digitos(c.getTelefone()), c.getEmail());
    }

    private static DadosNfe.Endereco endereco(Endereco e) {
        return new DadosNfe.Endereco(e.getLogradouro(), e.getNumero(), e.getComplemento(), e.getBairro(),
                e.getMunicipio(), e.getCodigoMunicipio(), e.getUf(), e.getCep());
    }

    private static Destino destino(Empresa empresa, Cliente cliente) {
        return empresa.getEndereco().getUf().equalsIgnoreCase(cliente.getEndereco().getUf())
                ? Destino.INTERNA : Destino.INTERESTADUAL;
    }

    private static boolean vazio(String v) {
        return v == null || v.isBlank();
    }

    private static String digitos(String v) {
        if (v == null) return null;
        String d = v.replaceAll("\\D", "");
        return d.isEmpty() ? null : d;
    }
}
