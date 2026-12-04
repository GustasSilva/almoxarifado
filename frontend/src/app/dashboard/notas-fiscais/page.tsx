"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { formatarDataHora, formatarMoeda } from "@/lib/formato";
import { NotaFiscalResumo, Page } from "@/types";
import { AmbienteBadge, StatusNotaBadge, useConfiguracaoFiscal } from "@/components/fiscal/rotulos";
import { Button } from "@/components/ui/button";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

export default function NotasFiscaisPage() {
  const router = useRouter();
  const [page, setPage] = useState(0);
  const { data: fiscal } = useConfiguracaoFiscal();
  const { data, isLoading } = useQuery<Page<NotaFiscalResumo>>({
    queryKey: ["notas-fiscais", "lista", page],
    queryFn: () => api.get("/api/notas-fiscais", { params: { page, size: 20 } }).then((r) => r.data),
    refetchInterval: (q) => (q.state.data?.content.some((n) => n.status === "PROCESSANDO") ? 3000 : false),
  });

  return (
    <div className="space-y-6">
      <p className="text-sm text-slate-600">
        NF-e emitidas pelo sistema. Para emitir, fature um pedido confirmado em Vendas.
        {fiscal && !fiscal.ativo && <span className="ml-1 text-amber-700">A emissão não está configurada neste servidor.</span>}
        {fiscal?.ativo && fiscal.ambiente && <span className="ml-2"><AmbienteBadge ambiente={fiscal.ambiente} /></span>}
      </p>

      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Nº NF-e</TableHead>
              <TableHead>Data</TableHead>
              <TableHead>Tipo</TableHead>
              <TableHead>Venda</TableHead>
              <TableHead>Destinatário</TableHead>
              <TableHead className="text-right">Valor</TableHead>
              <TableHead>Situação</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>
            )}
            {data?.content.length === 0 && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Nenhuma nota emitida.</TableCell></TableRow>
            )}
            {data?.content.map((n) => (
              <TableRow key={n.id} className="cursor-pointer" onClick={() => router.push(`/dashboard/vendas/${n.vendaId}`)}>
                <TableCell className="font-mono">{n.numero ?? "—"}</TableCell>
                <TableCell className="text-sm text-slate-500">{formatarDataHora(n.autorizadaEm ?? n.criadoEm)}</TableCell>
                <TableCell>{n.finalidade === "DEVOLUCAO" ? "Devolução" : "Venda"}</TableCell>
                <TableCell className="font-mono">
                  <Link href={`/dashboard/vendas/${n.vendaId}`} className="text-blue-700 hover:underline" onClick={(e) => e.stopPropagation()}>
                    {n.vendaNumero}
                  </Link>
                </TableCell>
                <TableCell className="whitespace-normal">{n.destinatario}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(n.valorTotal)}</TableCell>
                <TableCell>
                  <div className="flex flex-wrap gap-1">
                    <StatusNotaBadge status={n.status} />
                    <AmbienteBadge ambiente={n.ambiente} />
                  </div>
                </TableCell>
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
