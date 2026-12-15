"use client";

import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { copiarTexto } from "@/lib/copiar";
import { mensagemErro } from "@/lib/erro";
import { formatarData, formatarMoeda, formatarQuantidade } from "@/lib/formato";
import { ItemSugestao, SugestaoCompra } from "@/types";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Copy } from "lucide-react";

const DIAS = [7, 15, 30, 45, 60, 90];

export default function ComprasPage() {
  const [dias, setDias] = useState(30);
  const { data, isLoading, error } = useQuery<SugestaoCompra>({
    queryKey: ["gestao", "sugestao-compra", dias],
    queryFn: () => api.get("/api/gestao/sugestao-compra", { params: { dias } }).then((r) => r.data),
    placeholderData: (anterior) => anterior,
  });

  // A API já manda em ordem de fornecedor, com os sem fornecedor no fim
  const grupos: { nome: string; itens: ItemSugestao[] }[] = [];
  for (const item of data?.itens ?? []) {
    const nome = item.fornecedorNome ?? "Sem fornecedor definido";
    const grupo = grupos.at(-1);
    if (grupo && grupo.itens[0].fornecedorId === item.fornecedorId) grupo.itens.push(item);
    else grupos.push({ nome, itens: [item] });
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div className="space-y-1">
          <label htmlFor="dias" className="text-sm font-medium">Comprar para durar</label>
          <select
            id="dias" className="block h-9 rounded-md border bg-white px-3 text-sm"
            value={dias} onChange={(e) => setDias(Number(e.target.value))}
          >
            {DIAS.map((d) => <option key={d} value={d}>{d} dias</option>)}
          </select>
        </div>
        {data && data.itens.length > 0 && (
          <p className="text-right">
            <span className="block text-xs text-slate-500">Custo estimado de {data.itens.length} {data.itens.length === 1 ? "produto" : "produtos"}</span>
            <span className="text-2xl font-semibold text-slate-800" data-testid="custo-estimado">{formatarMoeda(data.custoEstimado)}</span>
            {data.itensSemPreco > 0 && (
              <span className="block text-xs text-slate-500">
                {data.itensSemPreco} sem preço de compra, fora da soma
              </span>
            )}
          </p>
        )}
      </div>

      <p className="text-sm text-slate-600">
        Entram os produtos com o disponível abaixo do estoque mínimo e os que venderam nos últimos 90 dias e acabaram.
        A quantidade repõe o mínimo e cobre as vendas do prazo escolhido, na embalagem de compra.
      </p>

      {error ? (
        <p className="rounded-lg border bg-white p-6 text-sm text-slate-600 shadow-xs">
          {mensagemErro(error, "Não foi possível montar a sugestão.")}
        </p>
      ) : isLoading || !data ? <Skeleton className="h-72" /> : grupos.length === 0 ? (
        <div className="rounded-lg border bg-white p-10 text-center shadow-xs">
          <p className="font-medium text-slate-800">Nada para comprar agora.</p>
          <p className="mt-1 text-sm text-slate-500">
            Nenhum produto está abaixo do mínimo. O estoque mínimo é definido no cadastro de cada produto.
          </p>
        </div>
      ) : grupos.map((g) => <Grupo key={g.itens[0].fornecedorId ?? "sem"} nome={g.nome} itens={g.itens} />)}

      {data && data.acabamAntes.length > 0 && <AcabamAntes dias={data.dias} itens={data.acabamAntes} />}
    </div>
  );
}

/** Acima do mínimo, então fora da lista; mas o estoque não chega ao fim do prazo. */
function AcabamAntes({ dias, itens }: { dias: number; itens: ItemSugestao[] }) {
  return (
    <section className="space-y-3 rounded-lg border bg-white p-5 shadow-xs" aria-labelledby="titulo-acabam">
      <div>
        <h3 id="titulo-acabam" className="font-semibold text-slate-800">Acima do mínimo, mas acabam antes de {dias} dias</h3>
        <p className="text-sm text-slate-600">
          Ficam fora da lista e da soma. Se algum costuma faltar, aumente o estoque mínimo no cadastro do produto.
        </p>
      </div>
      <div className="rounded-md border">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Produto</TableHead>
              <TableHead className="text-right">Disponível</TableHead>
              <TableHead className="text-right">Mínimo</TableHead>
              <TableHead className="text-right">Vende por dia</TableHead>
              <TableHead className="text-right">Dura</TableHead>
              <TableHead className="text-right">Comprar</TableHead>
              <TableHead className="text-right">Custo estimado</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {itens.map((i) => (
              <TableRow key={i.produtoId}>
                <TableCell className="max-w-80 whitespace-normal">
                  <span className="font-medium text-slate-800">{i.nome}</span>
                  <span className="block text-xs text-slate-500">{i.codigo}{i.fornecedorNome && ` · ${i.fornecedorNome}`}</span>
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">{formatarQuantidade(i.disponivel)} {i.unidade}</TableCell>
                <TableCell className="text-right font-mono tabular-nums">
                  {i.minimo > 0 ? formatarQuantidade(i.minimo) : <span className="font-sans text-xs text-slate-500">não definido</span>}
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">{formatarQuantidade(i.vendaPorDia)}</TableCell>
                <TableCell className="text-right font-medium tabular-nums">{i.coberturaDias} {i.coberturaDias === 1 ? "dia" : "dias"}</TableCell>
                <TableCell className="text-right font-mono tabular-nums">{formatarQuantidade(i.quantidadeCompra)} {i.unidadeCompra}</TableCell>
                <TableCell className="text-right font-mono tabular-nums">{i.custoEstimado == null ? "—" : formatarMoeda(i.custoEstimado)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>
    </section>
  );
}

function Grupo({ nome, itens }: { nome: string; itens: ItemSugestao[] }) {
  const total = itens.reduce((soma, i) => soma + (i.custoEstimado ?? 0), 0);

  async function copiar() {
    const linhas = itens.map((i) => `- ${formatarQuantidade(i.quantidadeCompra)} ${i.unidadeCompra} ${i.nome} (${i.codigo})`);
    if (await copiarTexto(linhas.join("\n"))) toast.success("Lista copiada.");
    else toast.error("O navegador não deixou copiar a lista.");
  }

  return (
    <section className="space-y-3 rounded-lg border bg-white p-5 shadow-xs" aria-label={nome}>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="font-semibold text-slate-800">{nome}</h3>
          <p className="text-xs text-slate-500">
            {itens.length} {itens.length === 1 ? "produto" : "produtos"}{total > 0 && ` · ${formatarMoeda(total)}`}
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={copiar}><Copy size={14} className="mr-2" />Copiar lista</Button>
      </div>
      <div className="rounded-md border">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Produto</TableHead>
              <TableHead className="text-right">Disponível</TableHead>
              <TableHead className="text-right">Mínimo</TableHead>
              <TableHead className="text-right">Vende por dia</TableHead>
              <TableHead className="text-right">Comprar</TableHead>
              <TableHead className="text-right">Último preço</TableHead>
              <TableHead className="text-right">Custo estimado</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {itens.map((i) => (
              <TableRow key={i.produtoId}>
                <TableCell className="max-w-80 whitespace-normal">
                  <span className="font-medium text-slate-800">{i.nome}</span>
                  <span className="block text-xs text-slate-500">{i.codigo}</span>
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">
                  {formatarQuantidade(i.disponivel)} {i.unidade}
                  {i.motivo === "ACABOU" && <span className="block font-sans text-xs text-slate-500">acabou</span>}
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">
                  {i.minimo > 0 ? formatarQuantidade(i.minimo) : <span className="font-sans text-xs text-slate-500">não definido</span>}
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">
                  {i.vendaPorDia > 0 ? formatarQuantidade(i.vendaPorDia) : <span className="font-sans text-xs text-slate-500">sem venda</span>}
                </TableCell>
                <TableCell className="text-right">
                  <span className="font-mono font-semibold tabular-nums">{formatarQuantidade(i.quantidadeCompra)} {i.unidadeCompra}</span>
                  {i.unidadeCompra !== i.unidade && (
                    <span className="block text-xs text-slate-500">{formatarQuantidade(i.quantidade)} {i.unidade}</span>
                  )}
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">
                  {i.ultimoPreco == null ? <span className="font-sans text-xs text-slate-500">sem preço</span> : `${formatarMoeda(i.ultimoPreco)}/${i.unidade}`}
                  {i.ultimaCompra && <span className="block font-sans text-xs text-slate-500">em {formatarData(i.ultimaCompra)}</span>}
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">{i.custoEstimado == null ? "—" : formatarMoeda(i.custoEstimado)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>
    </section>
  );
}
