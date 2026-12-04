"use client";

import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarQuantidade } from "@/lib/formato";
import { InventarioResponse, Page, Produto } from "@/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { ClipboardCheck, Search } from "lucide-react";

function numero(texto: string) {
  return Number(texto.replace(",", "."));
}

export default function InventarioPage() {
  const qc = useQueryClient();
  const [busca, setBusca] = useState("");
  const [contagens, setContagens] = useState<Record<number, string>>({});

  const { data: produtos, isLoading } = useQuery<Page<Produto>>({
    queryKey: ["produtos-todos"],
    queryFn: () => api.get("/api/produtos?size=2000&sort=nome").then((r) => r.data),
  });

  const ativos = useMemo(() => produtos?.content.filter((p) => p.ativo) ?? [], [produtos]);
  const termo = busca.trim().toLowerCase();
  const filtrados = termo
    ? ativos.filter((p) => [p.codigo, p.nome, p.gtin ?? ""].some((v) => v.toLowerCase().includes(termo)))
    : ativos;

  const preenchidas = Object.entries(contagens).filter(([, v]) => v.trim() !== "");
  const invalida = preenchidas.some(([, v]) => !Number.isFinite(numero(v)) || numero(v) < 0);

  const lancar = useMutation({
    mutationFn: () => api.post<InventarioResponse>("/api/movimentacoes/inventario", {
      contagens: preenchidas.map(([id, v]) => ({ produtoId: Number(id), quantidadeContada: numero(v) })),
    }),
    onSuccess: ({ data }) => {
      toast.success(`${data.ajustados} produto(s) ajustado(s), ${data.semDiferenca} sem diferença.`);
      setContagens({});
      for (const chave of ["produtos-todos", "produtos", "movimentacoes", "dashboard"]) {
        qc.invalidateQueries({ queryKey: [chave] });
      }
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao lançar o inventário")),
  });

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between gap-4">
        <p className="text-sm text-slate-500">
          Digite o que foi contado. Só os produtos preenchidos entram; a diferença vira ajuste de inventário.
        </p>
        <Button
          onClick={() => lancar.mutate()}
          disabled={preenchidas.length === 0 || invalida || lancar.isPending}
          className="bg-blue-700 hover:bg-blue-800 shrink-0"
        >
          <ClipboardCheck size={16} className="mr-2" />
          {lancar.isPending ? "Lançando..." : `Lançar contagem (${preenchidas.length})`}
        </Button>
      </div>

      <div className="relative max-w-sm">
        <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
        <Input
          className="pl-8"
          placeholder="Buscar por código, nome ou código de barras"
          aria-label="Buscar produto"
          value={busca}
          onChange={(e) => setBusca(e.target.value)}
        />
      </div>

      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Código</TableHead>
              <TableHead>Produto</TableHead>
              <TableHead>UN</TableHead>
              <TableHead className="text-right">No sistema</TableHead>
              <TableHead className="w-36">Contado</TableHead>
              <TableHead className="text-right">Diferença</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && (
              <TableRow><TableCell colSpan={6} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>
            )}
            {filtrados.map((p) => {
              const valor = contagens[p.id] ?? "";
              const diferenca = valor.trim() === "" ? null : numero(valor) - p.estoqueAtual;
              return (
                <TableRow key={p.id}>
                  <TableCell className="font-mono text-sm">{p.codigo}</TableCell>
                  <TableCell className="font-medium">{p.nome}</TableCell>
                  <TableCell>{p.unidadeMedida}</TableCell>
                  <TableCell className="text-right font-mono">{formatarQuantidade(p.estoqueAtual)}</TableCell>
                  <TableCell>
                    <Input
                      type="number" min={0} step="0.001"
                      aria-label={`Contagem de ${p.codigo}`}
                      value={valor}
                      onChange={(e) => setContagens((c) => ({ ...c, [p.id]: e.target.value }))}
                    />
                  </TableCell>
                  <TableCell className={`text-right font-mono ${
                    diferenca == null || diferenca === 0 ? "text-slate-400" : diferenca > 0 ? "text-emerald-600" : "text-red-600"
                  }`}>
                    {diferenca == null ? "" : `${diferenca > 0 ? "+" : ""}${formatarQuantidade(Math.round(diferenca * 1000) / 1000)}`}
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      </div>
    </div>
  );
}
