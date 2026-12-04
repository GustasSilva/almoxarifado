"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { formatarMoeda } from "@/lib/formato";
import { PainelMei, ResumoTitulos } from "@/types";
import { ESTADO_TETO, IconeEstado, Medidor, formatarPercentual, nivelTeto } from "./medidor";

/** Teto do MEI e contas vencidas, para o dashboard. Sem empresa cadastrada, o cartão do teto some. */
export function CartoesFinanceiros() {
  const { data: painel } = useQuery<PainelMei>({
    queryKey: ["mei", "painel", null],
    queryFn: () => api.get("/api/mei/painel").then((r) => r.data),
    retry: false,
  });
  const { data: receber } = useQuery<ResumoTitulos>({
    queryKey: ["titulos", "resumo", "RECEBER"],
    queryFn: () => api.get("/api/titulos/resumo", { params: { tipo: "RECEBER" } }).then((r) => r.data),
  });
  const { data: pagar } = useQuery<ResumoTitulos>({
    queryKey: ["titulos", "resumo", "PAGAR"],
    queryFn: () => api.get("/api/titulos/resumo", { params: { tipo: "PAGAR" } }).then((r) => r.data),
  });

  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
      {painel && (
        <Link href="/dashboard/mei" className="rounded-lg border bg-white p-5 shadow-xs hover:shadow-md transition-shadow block space-y-3">
          <div className="flex items-baseline justify-between gap-3">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Limite do MEI em {painel.ano}</p>
            <p className="text-sm text-slate-500">{formatarMoeda(painel.receita)} de {formatarMoeda(painel.limite)}</p>
          </div>
          <p className="text-3xl font-semibold text-slate-900" data-testid="dashboard-teto">{formatarPercentual(painel.percentual)}</p>
          <Medidor percentual={painel.percentual} nivel={nivelTeto(painel.faixa)} marcas={[70, 90, 100]} rotulo="Limite do MEI usado" />
          <p className="flex items-center gap-2 text-sm text-slate-700">
            <IconeEstado nivel={nivelTeto(painel.faixa)} />{ESTADO_TETO[painel.faixa]}
          </p>
        </Link>
      )}
      <div className="rounded-lg border bg-white p-5 shadow-xs space-y-3">
        <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Contas</p>
        <dl className="grid grid-cols-2 gap-4">
          <Linha
            href="/dashboard/contas?tipo=RECEBER&situacao=VENCIDOS" rotulo="A receber vencido"
            valor={receber?.vencido} alerta={(receber?.vencido ?? 0) > 0} nota={`${formatarMoeda(receber?.emAberto ?? 0)} em aberto`}
          />
          <Linha
            href="/dashboard/contas?tipo=PAGAR" rotulo="A pagar em 7 dias"
            valor={pagar?.venceEm7Dias} alerta={false}
            nota={(pagar?.vencido ?? 0) > 0 ? `${formatarMoeda(pagar!.vencido)} já vencido` : "Nada vencido"}
            notaAlerta={(pagar?.vencido ?? 0) > 0}
          />
        </dl>
      </div>
    </div>
  );
}

function Linha({ href, rotulo, valor, alerta, nota, notaAlerta = false }: {
  href: string; rotulo: string; valor?: number; alerta: boolean; nota: string; notaAlerta?: boolean;
}) {
  return (
    <Link href={href} className="rounded-md p-2 -m-2 hover:bg-slate-50">
      <dt className="text-sm text-slate-500">{rotulo}</dt>
      <dd className={`text-2xl font-semibold ${alerta ? "text-red-700" : "text-slate-800"}`}>{formatarMoeda(valor ?? 0)}</dd>
      <dd className={`text-xs ${notaAlerta ? "text-red-700" : "text-slate-500"}`}>{nota}</dd>
    </Link>
  );
}
