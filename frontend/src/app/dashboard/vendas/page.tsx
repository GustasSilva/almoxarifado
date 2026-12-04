"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { formatarDataHora, formatarMoeda } from "@/lib/formato";
import { Page, StatusVenda, VendaResumo } from "@/types";
import { FORMAS, StatusVendaBadge } from "@/components/venda/rotulos";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Plus, ShoppingCart } from "lucide-react";

const FILTROS: [StatusVenda | null, string][] = [
  [null, "Todas"], ["ORCAMENTO", "Orçamentos"], ["CONFIRMADA", "Confirmadas"],
  ["FATURADA", "Faturadas"], ["ENTREGUE", "Entregues"], ["CANCELADA", "Canceladas"],
];

export default function VendasPage() {
  const router = useRouter();
  const [status, setStatus] = useState<StatusVenda | null>(null);
  const [page, setPage] = useState(0);

  const { data, isLoading } = useQuery<Page<VendaResumo>>({
    queryKey: ["vendas", status, page],
    queryFn: () => api.get("/api/vendas", { params: { status: status ?? undefined, page, size: 20 } }).then((r) => r.data),
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap gap-1" role="group" aria-label="Filtrar por situação">
          {FILTROS.map(([f, rotulo]) => (
            <Button
              key={rotulo} size="sm" variant={status === f ? "default" : "outline"}
              className={status === f ? "bg-slate-800 hover:bg-slate-900" : ""}
              aria-pressed={status === f}
              onClick={() => { setStatus(f); setPage(0); }}
            >
              {rotulo}
            </Button>
          ))}
        </div>
        <div className="flex gap-2">
          <Link href="/dashboard/balcao"><Button variant="outline"><ShoppingCart size={16} className="mr-2" />Balcão</Button></Link>
          <Link href="/dashboard/vendas/novo">
            <Button className="bg-blue-700 hover:bg-blue-800"><Plus size={16} className="mr-2" />Novo orçamento</Button>
          </Link>
        </div>
      </div>

      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Nº</TableHead>
              <TableHead>Data</TableHead>
              <TableHead>Cliente</TableHead>
              <TableHead className="text-right">Itens</TableHead>
              <TableHead>Pagamento</TableHead>
              <TableHead className="text-right">Total</TableHead>
              <TableHead>Situação</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>
            )}
            {data?.content.length === 0 && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Nenhuma venda.</TableCell></TableRow>
            )}
            {data?.content.map((v) => (
              <TableRow key={v.id} className="cursor-pointer" onClick={() => router.push(`/dashboard/vendas/${v.id}`)}>
                <TableCell className="font-mono">
                  <Link href={`/dashboard/vendas/${v.id}`} className="text-blue-700 hover:underline">{v.numero}</Link>
                </TableCell>
                <TableCell className="text-sm text-slate-500">{formatarDataHora(v.criadoEm)}</TableCell>
                <TableCell>
                  {v.clienteNome ?? <span className="text-slate-400">Consumidor</span>}
                  {v.balcao && <Badge variant="outline" className="ml-2">Balcão</Badge>}
                </TableCell>
                <TableCell className="text-right">{v.quantidadeItens}</TableCell>
                <TableCell>{FORMAS[v.formaPagamento]}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(v.total)}</TableCell>
                <TableCell><StatusVendaBadge status={v.status} /></TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>

      {data && data.totalPages > 1 && (
        <div className="flex justify-end gap-2">
          <Button variant="outline" size="sm" onClick={() => setPage((p) => p - 1)} disabled={page === 0}>Anterior</Button>
          <span className="text-sm text-slate-500 self-center">Página {page + 1} de {data.totalPages}</span>
          <Button variant="outline" size="sm" onClick={() => setPage((p) => p + 1)} disabled={page >= data.totalPages - 1}>Próxima</Button>
        </div>
      )}
    </div>
  );
}
