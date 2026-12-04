"use client";

import { useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarMoeda } from "@/lib/formato";
import { FormaPagamento, Page, Produto, Venda } from "@/types";
import { ItemEditavel, ItensVenda, itensValidos, numero, totalItem } from "@/components/venda/itens-venda";
import { FORMAS } from "@/components/venda/rotulos";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { CheckCircle2 } from "lucide-react";
import { AvisoCaixaFechado } from "@/components/financeiro/rotulos";

const FORMAS_BALCAO: FormaPagamento[] = ["DINHEIRO", "PIX", "DEBITO", "CREDITO"];

export default function BalcaoPage() {
  const qc = useQueryClient();
  const [itens, setItens] = useState<ItemEditavel[]>([]);
  const [forma, setForma] = useState<FormaPagamento>("DINHEIRO");
  const [desconto, setDesconto] = useState("");
  const [recebido, setRecebido] = useState("");
  const [chave, setChave] = useState("");
  const [ultima, setUltima] = useState<Venda | null>(null);

  const { data: produtos } = useQuery<Page<Produto>>({
    queryKey: ["produtos-todos"],
    queryFn: () => api.get("/api/produtos?size=2000&sort=nome").then((r) => r.data),
  });

  const subtotal = itens.reduce((soma, i) => soma + totalItem(i), 0);
  const valorDesconto = desconto.trim() === "" ? 0 : numero(desconto);
  const descontoInvalido = !Number.isFinite(valorDesconto) || valorDesconto < 0 || valorDesconto > subtotal;
  const total = Math.round((subtotal - (descontoInvalido ? 0 : valorDesconto)) * 100) / 100;
  const valorRecebido = numero(recebido);
  const troco = forma === "DINHEIRO" && Number.isFinite(valorRecebido) ? valorRecebido - total : null;

  const finalizar = useMutation({
    mutationFn: () => api.post<Venda>("/api/vendas/balcao", {
      venda: {
        formaPagamento: forma,
        desconto: valorDesconto || 0,
        itens: itens.map((i) => ({ produtoId: i.produtoId, quantidade: numero(i.quantidade), precoUnitario: numero(i.preco) })),
      },
      chaveNota: chave.trim() || null,
    }),
    onSuccess: ({ data }) => {
      toast.success(`Venda nº ${data.numero} finalizada.`);
      setUltima(data);
      setItens([]);
      setDesconto("");
      setRecebido("");
      setChave("");
      for (const k of ["produtos-todos", "produtos", "movimentacoes", "vendas", "dashboard", "caixa"]) {
        qc.invalidateQueries({ queryKey: [k] });
      }
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao finalizar a venda")),
  });

  const pronto = itensValidos(itens) && !descontoInvalido && (troco == null || troco >= 0) && !finalizar.isPending;

  return (
    <div className="space-y-4">
    <AvisoCaixaFechado />
    <div className="grid gap-6 lg:grid-cols-[1fr_20rem]">
      <ItensVenda itens={itens} onChange={setItens} produtos={produtos?.content ?? []} autoFocus />

      <div className="space-y-4 rounded-lg border bg-white p-4 shadow-xs self-start">
        <div className="flex justify-between text-sm text-slate-600">
          <span>Subtotal</span>
          <span className="font-mono">{formatarMoeda(subtotal)}</span>
        </div>
        <div className="space-y-1">
          <Label htmlFor="desconto">Desconto (R$)</Label>
          <Input
            id="desconto" inputMode="decimal" placeholder="0,00"
            aria-invalid={descontoInvalido}
            value={desconto} onChange={(e) => setDesconto(e.target.value)}
          />
        </div>
        <div className="flex justify-between items-baseline border-t pt-3">
          <span className="font-semibold">Total</span>
          <span className="text-2xl font-bold font-mono" data-testid="total-balcao">{formatarMoeda(total)}</span>
        </div>

        <div className="space-y-1">
          <Label>Pagamento</Label>
          <div className="grid grid-cols-2 gap-2">
            {FORMAS_BALCAO.map((f) => (
              <Button
                key={f} type="button" variant={forma === f ? "default" : "outline"}
                className={forma === f ? "bg-blue-700 hover:bg-blue-800" : ""}
                aria-pressed={forma === f}
                onClick={() => setForma(f)}
              >
                {FORMAS[f]}
              </Button>
            ))}
          </div>
        </div>

        {forma === "DINHEIRO" && (
          <div className="space-y-1">
            <Label htmlFor="recebido">Recebido (R$)</Label>
            <Input id="recebido" inputMode="decimal" value={recebido} onChange={(e) => setRecebido(e.target.value)} />
            {troco != null && (
              <p className={`text-sm ${troco < 0 ? "text-red-600" : "text-slate-600"}`}>
                {troco < 0 ? `Faltam ${formatarMoeda(-troco)}` : <>Troco: <strong>{formatarMoeda(troco)}</strong></>}
              </p>
            )}
          </div>
        )}

        <div className="space-y-1">
          <Label htmlFor="chave">Chave da nota (se emitiu)</Label>
          <Input
            id="chave" placeholder="44 caracteres do DANFE" className="font-mono text-xs"
            value={chave} onChange={(e) => setChave(e.target.value)}
          />
        </div>

        <Button className="w-full h-11 bg-emerald-600 hover:bg-emerald-700" disabled={!pronto} onClick={() => finalizar.mutate()}>
          <CheckCircle2 size={18} className="mr-2" />
          {finalizar.isPending ? "Finalizando..." : "Finalizar venda"}
        </Button>

        {ultima && (
          <p className="text-sm text-slate-500">
            Última: <Link className="text-blue-700 underline" href={`/dashboard/vendas/${ultima.id}`}>venda nº {ultima.numero}</Link>
            {" "}de {formatarMoeda(ultima.total)}
          </p>
        )}
      </div>
    </div>
    </div>
  );
}
