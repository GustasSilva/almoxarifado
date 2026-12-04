"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { formatarData, formatarMoeda } from "@/lib/formato";
import { Titulo } from "@/types";
import { StatusTituloBadge } from "./rotulos";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

/** Parcelas a receber da venda a prazo. Receber é na tela de contas. */
export function ParcelasDaVenda({ vendaId }: { vendaId: number }) {
  const { data: parcelas } = useQuery<Titulo[]>({
    queryKey: ["titulos", "venda", vendaId],
    queryFn: () => api.get(`/api/titulos/venda/${vendaId}`).then((r) => r.data),
  });
  if (!parcelas?.length) return null;
  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between">
        <h3 className="text-sm font-semibold uppercase tracking-wide text-slate-600">Parcelas</h3>
        <Link href="/dashboard/contas?tipo=RECEBER" className="text-sm text-blue-700 hover:underline">Receber em Contas</Link>
      </div>
      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Parcela</TableHead>
              <TableHead>Vencimento</TableHead>
              <TableHead className="text-right">Valor</TableHead>
              <TableHead className="text-right">Saldo</TableHead>
              <TableHead>Situação</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {parcelas.map((p) => (
              <TableRow key={p.id}>
                <TableCell>{p.parcela}/{p.totalParcelas}</TableCell>
                <TableCell className="font-mono text-sm">{formatarData(p.vencimento)}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(p.valor)}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(p.saldo)}</TableCell>
                <TableCell><StatusTituloBadge titulo={p} /></TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>
    </div>
  );
}
