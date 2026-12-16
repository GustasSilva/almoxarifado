"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { formatarMoeda, formatarQuantidade } from "@/lib/formato";
import { DashboardResponse, PainelMei, ResumoTitulos } from "@/types";
import { ESTADO_TETO, IconeEstado, Medidor, formatarPercentual, nivelTeto } from "@/components/mei/medidor";
import { Skeleton } from "@/components/ui/skeleton";
import { Cartao } from "./cartao";

const ALERTAS_VISIVEIS = 4;

/** O que pode pedir uma ação: limite do MEI, contas e estoque baixo. */
export function Acompanhar() {
  const { data: painel } = useQuery<PainelMei>({
    queryKey: ["mei", "painel", null],
    queryFn: () => api.get("/api/mei/painel").then((r) => r.data),
    retry: false,
  });

  return (
    <section aria-labelledby="titulo-acompanhar" className="space-y-4">
      <h3 id="titulo-acompanhar" className="text-lg font-semibold text-slate-900">Para acompanhar</h3>
      <div className={`grid gap-4 ${painel ? "lg:grid-cols-3" : "lg:grid-cols-2"}`}>
        {/* Sem empresa cadastrada não há limite para mostrar */}
        {painel && <LimiteMei painel={painel} />}
        <Contas />
        <EstoqueBaixo />
      </div>
    </section>
  );
}

function LimiteMei({ painel }: { painel: PainelMei }) {
  const nivel = nivelTeto(painel.faixa);
  return (
    <Cartao titulo={`Limite do MEI em ${painel.ano}`} link={{ href: "/dashboard/mei", texto: "Ver painel" }}>
      <p className="text-3xl font-semibold text-slate-900" data-testid="dashboard-teto">{formatarPercentual(painel.percentual)}</p>
      <p className="mb-4 mt-1 text-sm text-slate-600">{formatarMoeda(painel.receita)} de {formatarMoeda(painel.limite)}</p>
      <Medidor percentual={painel.percentual} nivel={nivel} marcas={[70, 90, 100]} rotulo="Limite do MEI usado" />
      <p className="mt-4 flex items-center gap-2 text-sm text-slate-700"><IconeEstado nivel={nivel} />{ESTADO_TETO[painel.faixa]}</p>
    </Cartao>
  );
}

function Contas() {
  const { data: receber } = useQuery<ResumoTitulos>({
    queryKey: ["titulos", "resumo", "RECEBER"],
    queryFn: () => api.get("/api/titulos/resumo", { params: { tipo: "RECEBER" } }).then((r) => r.data),
  });
  const { data: pagar } = useQuery<ResumoTitulos>({
    queryKey: ["titulos", "resumo", "PAGAR"],
    queryFn: () => api.get("/api/titulos/resumo", { params: { tipo: "PAGAR" } }).then((r) => r.data),
  });
  const pagarVencido = pagar?.vencido ?? 0;

  return (
    <Cartao titulo="Contas" link={{ href: "/dashboard/contas", texto: "Ver contas" }}>
      <dl className="space-y-4">
        <Conta
          href="/dashboard/contas?tipo=RECEBER&situacao=VENCIDOS" rotulo="A receber vencido" valor={receber?.vencido}
          alerta={(receber?.vencido ?? 0) > 0} nota={`${formatarMoeda(receber?.emAberto ?? 0)} em aberto`}
        />
        <Conta
          href="/dashboard/contas?tipo=PAGAR" rotulo="A pagar em 7 dias" valor={pagar?.venceEm7Dias}
          nota={pagarVencido > 0 ? `${formatarMoeda(pagarVencido)} já vencido` : "Nada vencido"} notaAlerta={pagarVencido > 0}
        />
      </dl>
    </Cartao>
  );
}

function Conta({ href, rotulo, valor, nota, alerta = false, notaAlerta = false }: {
  href: string; rotulo: string; valor?: number; nota: string; alerta?: boolean; notaAlerta?: boolean;
}) {
  return (
    <Link href={href} className="-mx-2 block rounded-md px-2 py-1 hover:bg-slate-50">
      <dt className="text-sm text-slate-600">{rotulo}</dt>
      <dd className={`text-2xl font-semibold ${alerta ? "text-red-700" : "text-slate-900"}`}>{formatarMoeda(valor ?? 0)}</dd>
      <dd className={`text-sm ${notaAlerta ? "text-red-700" : "text-slate-500"}`}>{nota}</dd>
    </Link>
  );
}

function EstoqueBaixo() {
  const { data } = useQuery<DashboardResponse>({
    queryKey: ["dashboard"],
    queryFn: () => api.get("/api/dashboard").then((r) => r.data),
    refetchInterval: 60_000,
  });
  if (!data) return <Skeleton className="h-64 rounded-xl" />;
  const alertas = data.alertasEstoqueMinimo;
  const restantes = alertas.length - ALERTAS_VISIVEIS;

  return (
    <Cartao titulo="Estoque baixo" link={{ href: "/dashboard/compras", texto: "Ver o que comprar" }}>
      {alertas.length === 0 ? (
        <p className="text-sm text-slate-600">Nenhum produto abaixo do mínimo.</p>
      ) : (
        <ul className="space-y-2.5 text-sm">
          {alertas.slice(0, ALERTAS_VISIVEIS).map((a) => (
            <li key={a.id} className="flex items-baseline justify-between gap-3">
              <span className="truncate text-slate-800" title={a.nome}>{a.nome}</span>
              <span className="shrink-0 tabular-nums text-slate-500">
                <strong className="font-semibold text-red-700">{formatarQuantidade(a.estoqueAtual)}</strong> de {formatarQuantidade(a.estoqueMinimo)}
              </span>
            </li>
          ))}
          {restantes > 0 && <li className="text-slate-500">e mais {restantes} {restantes === 1 ? "produto" : "produtos"}</li>}
        </ul>
      )}
      <p className="mt-4 border-t border-slate-100 pt-3 text-sm text-slate-600">
        {formatarMoeda(Math.round(data.estoque.valorTotalEmEstoque * 100) / 100)} em estoque, {data.estoque.produtosAtivos} {data.estoque.produtosAtivos === 1 ? "produto ativo" : "produtos ativos"}
      </p>
    </Cartao>
  );
}
