"use client";

import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { baixarArquivo } from "@/lib/baixar";
import { mensagemErro } from "@/lib/erro";
import { formatarDocumento, formatarMoeda } from "@/lib/formato";
import { Cliente, FormaPagamento, Page, Produto, Venda } from "@/types";
import { ItemEditavel, ItensVenda, itensValidos, numero, paraCampo, totalItem } from "./itens-venda";
import { Confirmacao } from "./confirmacao";
import { FORMAS } from "./rotulos";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { CheckCircle2, FileDown, Save, XCircle } from "lucide-react";

function rotuloCliente(c: { nome: string; cpfCnpj?: string | null }) {
  return c.cpfCnpj ? `${c.nome} — ${formatarDocumento(c.cpfCnpj)}` : c.nome;
}

function itensDaVenda(venda?: Venda): ItemEditavel[] {
  return (venda?.itens ?? []).map((i) => ({
    produtoId: i.produto.id, codigo: i.produto.codigo, nome: i.produto.nome, unidade: i.produto.unidadeMedida,
    quantidade: paraCampo(i.quantidade, "quantidade"), preco: paraCampo(i.precoUnitario, "preco"),
  }));
}

/** Orçamento novo ou em aberto: cliente, itens, desconto, pagamento e validade. */
export function FormVenda({ venda, onSalvo }: { venda?: Venda; onSalvo: (v: Venda) => void }) {
  const qc = useQueryClient();
  const [clienteTexto, setClienteTexto] = useState(venda?.cliente ? rotuloCliente(venda.cliente) : "");
  const [itens, setItens] = useState<ItemEditavel[]>(() => itensDaVenda(venda));
  const [forma, setForma] = useState<FormaPagamento>(venda?.formaPagamento ?? "PIX");
  const [prazo, setPrazo] = useState(venda?.prazoDias != null ? String(venda.prazoDias) : "");
  const [parcelas, setParcelas] = useState(venda?.parcelas != null ? String(venda.parcelas) : "1");
  const [validade, setValidade] = useState(venda?.validoAte ?? "");
  const [desconto, setDesconto] = useState(venda && venda.desconto > 0 ? paraCampo(venda.desconto, "preco") : "");
  const [observacao, setObservacao] = useState(venda?.observacao ?? "");
  const [cancelando, setCancelando] = useState(false);

  const { data: produtos } = useQuery<Page<Produto>>({
    queryKey: ["produtos-todos"],
    queryFn: () => api.get("/api/produtos?size=2000&sort=nome").then((r) => r.data),
  });
  const { data: clientes } = useQuery<Page<Cliente>>({
    queryKey: ["clientes-todos"],
    queryFn: () => api.get("/api/clientes?size=2000&sort=nome").then((r) => r.data),
  });

  const ativos = useMemo(() => clientes?.content.filter((c) => c.ativo) ?? [], [clientes]);
  const cliente = ativos.find((c) => rotuloCliente(c) === clienteTexto)
    ?? (venda?.cliente && rotuloCliente(venda.cliente) === clienteTexto ? venda.cliente : undefined);
  const clienteInvalido = clienteTexto.trim() !== "" && !cliente;
  const prazoCadastro = cliente && "prazoDias" in cliente ? cliente.prazoDias : undefined;

  const subtotal = itens.reduce((s, i) => s + totalItem(i), 0);
  const valorDesconto = desconto.trim() === "" ? 0 : numero(desconto);
  const descontoInvalido = !Number.isFinite(valorDesconto) || valorDesconto < 0 || valorDesconto > subtotal;
  const prazoInvalido = prazo.trim() !== "" && !(Number.isInteger(numero(prazo)) && numero(prazo) >= 0);
  const parcelasInvalidas = forma === "PRAZO" && !(Number.isInteger(numero(parcelas)) && numero(parcelas) >= 1 && numero(parcelas) <= 12);

  const corpo = {
    clienteId: cliente?.id ?? null,
    formaPagamento: forma,
    prazoDias: forma === "PRAZO" && prazo.trim() !== "" ? numero(prazo) : null,
    parcelas: forma === "PRAZO" && !parcelasInvalidas ? numero(parcelas) : null,
    desconto: Number.isFinite(valorDesconto) ? valorDesconto : 0,
    validoAte: validade || null,
    observacao: observacao.trim() || null,
    itens: itens.map((i) => ({ produtoId: i.produtoId, quantidade: numero(i.quantidade), precoUnitario: numero(i.preco) })),
  };
  const [salvoComo, setSalvoComo] = useState(() => (venda ? JSON.stringify(corpo) : ""));
  const alterado = JSON.stringify(corpo) !== salvoComo;
  const valido = itensValidos(itens) && !clienteInvalido && !descontoInvalido && !prazoInvalido && !parcelasInvalidas
    && (forma !== "PRAZO" || cliente != null);

  function atualizarListas() {
    for (const k of ["vendas", "produtos-todos", "produtos", "dashboard"]) qc.invalidateQueries({ queryKey: [k] });
  }

  async function salvar() {
    const { data } = venda
      ? await api.put<Venda>(`/api/vendas/${venda.id}`, corpo)
      : await api.post<Venda>("/api/vendas", corpo);
    setSalvoComo(JSON.stringify(corpo));
    return data;
  }

  const gravar = useMutation({
    mutationFn: salvar,
    onSuccess: (data) => {
      toast.success(venda ? "Orçamento salvo." : `Orçamento nº ${data.numero} criado.`);
      atualizarListas();
      onSalvo(data);
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao salvar o orçamento")),
  });

  const confirmar = useMutation({
    mutationFn: async () => {
      if (alterado) await salvar();
      return (await api.post<Venda>(`/api/vendas/${venda!.id}/confirmar`)).data;
    },
    onSuccess: (data) => {
      toast.success(`Pedido nº ${data.numero} confirmado. Estoque reservado.`);
      atualizarListas();
      onSalvo(data);
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao confirmar o pedido")),
  });

  const cancelar = useMutation({
    mutationFn: () => api.post<Venda>(`/api/vendas/${venda!.id}/cancelar`),
    onSuccess: ({ data }) => {
      toast.success("Orçamento cancelado.");
      setCancelando(false);
      atualizarListas();
      onSalvo(data);
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao cancelar")),
  });

  const ocupado = gravar.isPending || confirmar.isPending || cancelar.isPending;

  return (
    <div className="space-y-6">
      <div className="grid gap-4 rounded-lg border bg-white p-4 shadow-xs md:grid-cols-2 lg:grid-cols-4">
        <div className="space-y-1 md:col-span-2">
          <Label htmlFor="cliente">Cliente</Label>
          <Input
            id="cliente" list="lista-clientes" placeholder="Em branco: consumidor não identificado"
            aria-invalid={clienteInvalido}
            value={clienteTexto} onChange={(e) => setClienteTexto(e.target.value)}
          />
          <datalist id="lista-clientes">
            {ativos.map((c) => <option key={c.id} value={rotuloCliente(c)} />)}
          </datalist>
          {clienteInvalido && <p className="text-xs text-red-600">Escolha um cliente da lista.</p>}
        </div>
        <div className="space-y-1">
          <Label htmlFor="forma">Pagamento</Label>
          <select
            id="forma" className="w-full border rounded-md px-3 py-2 text-sm bg-white"
            value={forma} onChange={(e) => setForma(e.target.value as FormaPagamento)}
          >
            {(Object.keys(FORMAS) as FormaPagamento[]).map((f) => <option key={f} value={f}>{FORMAS[f]}</option>)}
          </select>
          {forma === "PRAZO" && !cliente && <p className="text-xs text-red-600">A prazo só para cliente cadastrado.</p>}
        </div>
        {forma === "PRAZO" ? (
          <div className="grid grid-cols-2 gap-2">
            <div className="space-y-1">
              <Label htmlFor="prazo">Prazo (dias)</Label>
              <Input
                id="prazo" inputMode="numeric" aria-invalid={prazoInvalido}
                placeholder={prazoCadastro ? `${prazoCadastro} (do cadastro)` : ""}
                value={prazo} onChange={(e) => setPrazo(e.target.value)}
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="parcelas">Parcelas</Label>
              <Input
                id="parcelas" inputMode="numeric" aria-invalid={parcelasInvalidas}
                value={parcelas} onChange={(e) => setParcelas(e.target.value)}
              />
            </div>
            <p className="col-span-2 text-xs text-slate-500">Uma parcela a cada prazo, contando do faturamento. Até 12.</p>
          </div>
        ) : <div className="hidden lg:block" />}
        <div className="space-y-1">
          <Label htmlFor="validade">Válido até</Label>
          <Input id="validade" type="date" value={validade} onChange={(e) => setValidade(e.target.value)} />
          {!validade && <p className="text-xs text-slate-500">Em branco: 10 dias.</p>}
        </div>
        <div className="space-y-1">
          <Label htmlFor="desconto-orc">Desconto (R$)</Label>
          <Input
            id="desconto-orc" inputMode="decimal" placeholder="0,00" aria-invalid={descontoInvalido}
            value={desconto} onChange={(e) => setDesconto(e.target.value)}
          />
        </div>
        <div className="space-y-1 md:col-span-2">
          <Label htmlFor="observacao">Observação</Label>
          <Input
            id="observacao" maxLength={500} placeholder="Endereço da obra, horário de entrega..."
            value={observacao} onChange={(e) => setObservacao(e.target.value)}
          />
        </div>
      </div>

      <ItensVenda itens={itens} onChange={setItens} produtos={produtos?.content ?? []} />

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="text-sm text-slate-600 space-x-4">
          <span>Subtotal <span className="font-mono">{formatarMoeda(subtotal)}</span></span>
          {valorDesconto > 0 && !descontoInvalido && <span>Desconto <span className="font-mono">−{formatarMoeda(valorDesconto)}</span></span>}
          <span className="text-lg font-bold text-slate-900">
            Total <span className="font-mono" data-testid="total-orcamento">
              {formatarMoeda(subtotal - (descontoInvalido ? 0 : valorDesconto))}
            </span>
          </span>
        </div>
        <div className="flex flex-wrap gap-2">
          {venda && (
            <>
              <Button variant="outline" disabled={ocupado} onClick={() => setCancelando(true)}>
                <XCircle size={16} className="mr-2" />Cancelar orçamento
              </Button>
              <Button
                variant="outline" disabled={alterado}
                title={alterado ? "Salve as alterações antes de imprimir" : undefined}
                onClick={() => baixarArquivo(`/api/vendas/${venda.id}/pdf`, `orcamento-${venda.numero}.pdf`)}
              >
                <FileDown size={16} className="mr-2" />PDF do orçamento
              </Button>
            </>
          )}
          <Button variant="outline" disabled={!valido || ocupado || (venda != null && !alterado)} onClick={() => gravar.mutate()}>
            <Save size={16} className="mr-2" />{venda ? "Salvar alterações" : "Salvar orçamento"}
          </Button>
          {venda && (
            <Button className="bg-blue-700 hover:bg-blue-800" disabled={!valido || ocupado} onClick={() => confirmar.mutate()}>
              <CheckCircle2 size={16} className="mr-2" />Confirmar pedido
            </Button>
          )}
        </div>
      </div>

      {venda && (
        <Confirmacao
          aberto={cancelando}
          titulo={`Cancelar o orçamento nº ${venda.numero}?`}
          descricao="O orçamento fica na lista como cancelado e não pode mais ser confirmado."
          acao="Cancelar orçamento" perigo ocupado={cancelar.isPending}
          onConfirmar={() => cancelar.mutate()} onFechar={() => setCancelando(false)}
        />
      )}
    </div>
  );
}
