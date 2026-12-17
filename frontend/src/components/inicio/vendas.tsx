"use client";

import { useState } from "react";
import Link from "next/link";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Bar, BarChart, CartesianGrid, LabelList, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarMoeda, formatarQuantidade } from "@/lib/formato";
import { GRAFICO } from "@/lib/cores";
import { cn } from "@/lib/utils";
import { FormaPagamento, PeriodoVendas, VendasPeriodo } from "@/types";
import { FORMAS } from "@/components/venda/rotulos";
import { Preco } from "@/components/preco";
import { Segmentado } from "@/components/ui/segmentado";
import { Skeleton } from "@/components/ui/skeleton";
import { TrendingDown, TrendingUp } from "lucide-react";
import { Parte, Quadro } from "./cartao";

const PERIODOS: { valor: PeriodoVendas; nome: string; titulo: string; anterior: string }[] = [
  { valor: "DIAS_7", nome: "7 dias", titulo: "nos últimos 7 dias", anterior: "nos 7 dias anteriores" },
  { valor: "DIAS_30", nome: "30 dias", titulo: "nos últimos 30 dias", anterior: "nos 30 dias anteriores" },
  { valor: "MESES_12", nome: "12 meses", titulo: "nos últimos 12 meses", anterior: "nos 12 meses anteriores" },
];

/** Cores categóricas na ordem validada para daltonismo; cada forma tem sempre a sua. */
const COR_DA_FORMA: Record<FormaPagamento, string> = {
  DINHEIRO: GRAFICO.azul,
  PIX: GRAFICO.laranja,
  DEBITO: GRAFICO.verde,
  CREDITO: GRAFICO.amarelo,
  PRAZO: GRAFICO.rosa,
};

const compacto = new Intl.NumberFormat("pt-BR", { notation: "compact", maximumFractionDigits: 1 });

/** aaaa-mm-dd como data local, sem passar pelo fuso UTC. */
function comoData(dia: string) {
  const [ano, mes, d] = dia.split("-").map(Number);
  return new Date(ano, mes - 1, d);
}

function rotuloEixo(dia: string, periodo: PeriodoVendas) {
  const data = comoData(dia);
  if (periodo === "MESES_12") return data.toLocaleDateString("pt-BR", { month: "short" }).replace(".", "");
  if (periodo === "DIAS_30") return data.toLocaleDateString("pt-BR", { day: "2-digit", month: "2-digit" });
  return data.toLocaleDateString("pt-BR", { weekday: "short", day: "numeric" }).replace(".", "");
}

function rotuloLongo(dia: string, periodo: PeriodoVendas) {
  return comoData(dia).toLocaleDateString("pt-BR", periodo === "MESES_12"
    ? { month: "long", year: "numeric" } : { weekday: "long", day: "numeric", month: "long" });
}

function contarVendas(quantas: number) {
  return quantas === 0 ? "nenhuma venda" : `${quantas} ${quantas === 1 ? "venda" : "vendas"}`;
}

/** Os gráficos principais do início: vendas no tempo, mais vendidos e formas de pagamento, no mesmo período. */
export function Vendas() {
  const [periodo, setPeriodo] = useState<PeriodoVendas>("DIAS_30");
  const { data, error, isPlaceholderData } = useQuery<VendasPeriodo>({
    queryKey: ["dashboard", "vendas", periodo],
    queryFn: () => api.get("/api/dashboard/vendas", { params: { periodo } }).then((r) => r.data),
    placeholderData: keepPreviousData,
    refetchInterval: 60_000,
  });

  return (
    <section aria-labelledby="titulo-vendas" className="space-y-4">
      <h2 id="titulo-vendas" className="sr-only">Vendas</h2>
      {error && !data ? (
        <p className="rounded-lg bg-white p-6 text-sm text-slate-600">{mensagemErro(error, "Não foi possível carregar as vendas.")}</p>
      ) : !data ? (
        <Skeleton className="h-[32rem] rounded-lg" />
      ) : (
        <div className={cn("space-y-4 transition-opacity", isPlaceholderData && "opacity-60")} aria-busy={isPlaceholderData}>
          <VendasNoTempo dados={data} periodo={periodo} onPeriodo={setPeriodo} />
          {data.vendas > 0 && (
            <Quadro className="lg:grid-cols-2">
              <MaisVendidos dados={data} />
              <FormasDePagamento dados={data} />
            </Quadro>
          )}
        </div>
      )}
    </section>
  );
}

function VendasNoTempo({ dados, periodo: escolhido, onPeriodo }: {
  dados: VendasPeriodo; periodo: PeriodoVendas; onPeriodo: (p: PeriodoVendas) => void;
}) {
  const periodo = PERIODOS.find((p) => p.valor === dados.periodo)!;
  const maior = Math.max(...dados.serie.map((p) => p.receita));

  return (
    <div className="rounded-lg bg-white p-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-7xl text-slate-900"><Preco valor={dados.receita} data-testid="vendas-total" /></p>
          <p className="mt-3 text-slate-700">vendidos {periodo.titulo}, já sem as devoluções</p>
          <Comparacao atual={dados.receita} anterior={dados.receitaAnterior} quando={periodo.anterior} />
        </div>
        <Segmentado rotulo="Período" opcoes={PERIODOS.map((p) => [p.valor, p.nome] as const)} valor={escolhido} onChange={onPeriodo} />
      </div>

      {dados.vendas === 0 ? (
        <p className="mt-6 rounded-md bg-slate-50 px-4 py-12 text-center text-sm text-slate-600">
          Nenhuma venda {periodo.titulo}. Elas aparecem aqui assim que você vender no{" "}
          <Link href="/dashboard/balcao" className="text-blue-700 underline">balcão</Link>.
        </p>
      ) : (
        <div className="relative mt-4">
          <div className="h-72" aria-hidden>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={dados.serie} barCategoryGap="18%" margin={{ top: 22, right: 4, bottom: 0, left: 0 }} accessibilityLayer={false}>
                <CartesianGrid vertical={false} stroke={GRAFICO.grade} />
                <XAxis
                  dataKey="inicio" tickFormatter={(d: string) => rotuloEixo(d, dados.periodo)}
                  interval="equidistantPreserveStart" minTickGap={14}
                  tick={{ fontSize: 12, fill: GRAFICO.rotulo }} axisLine={{ stroke: GRAFICO.linha }} tickLine={false}
                />
                <YAxis
                  width={44} niceTicks="snap125" tick={{ fontSize: 12, fill: GRAFICO.rotulo }} axisLine={false} tickLine={false}
                  tickFormatter={(v: number) => (Math.abs(v) >= 10000 ? compacto.format(v) : v.toLocaleString("pt-BR"))}
                />
                <Tooltip cursor={{ fill: GRAFICO.realce }} content={<Dica periodo={dados.periodo} />} />
                <Bar dataKey="receita" fill={GRAFICO.azul} activeBar={{ fill: GRAFICO.azulForte }} maxBarSize={28} radius={[3, 3, 0, 0]} isAnimationActive={false}>
                  <LabelList dataKey="receita" content={(props) => <RotuloMaior {...props} maior={maior} />} />
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
          <table className="sr-only">
            <caption>Vendas {periodo.titulo}</caption>
            <thead><tr><th>{dados.periodo === "MESES_12" ? "Mês" : "Dia"}</th><th>Valor</th><th>Vendas</th></tr></thead>
            <tbody>
              {dados.serie.map((p) => (
                <tr key={p.inicio}><td>{rotuloLongo(p.inicio, dados.periodo)}</td><td>{formatarMoeda(p.receita)}</td><td>{p.vendas}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <p className="mt-5 border-t border-slate-200 pt-4 text-sm text-slate-600">
        Hoje: <Forte>{formatarMoeda(dados.receitaHoje)}</Forte>, {contarVendas(dados.vendasHoje)}.
        {dados.vendas > 0 && (
          <> No período, <Forte>{dados.vendas.toLocaleString("pt-BR")}</Forte> {dados.vendas === 1 ? "venda" : "vendas"}, <Forte>{formatarMoeda(dados.valorMedio)}</Forte> em média cada.</>
        )}
      </p>
    </div>
  );
}

function Forte({ children }: { children: React.ReactNode }) {
  return <strong className="font-semibold text-slate-900 tabular-nums">{children}</strong>;
}

function Comparacao({ atual, anterior, quando }: { atual: number; anterior?: number | null; quando: string }) {
  if (anterior == null || anterior <= 0) return null;
  const variacao = Math.round(((atual - anterior) / anterior) * 100);
  const texto = variacao === 0 ? `Igual ao que vendeu ${quando}` : `${Math.abs(variacao)}% a ${variacao > 0 ? "mais" : "menos"} que ${quando}`;
  return (
    <p className={cn("mt-1 flex items-center gap-1.5 text-sm font-medium",
      variacao > 0 ? "text-[#006c10]" : variacao < 0 ? "text-red-700" : "text-slate-600")}>
      {variacao > 0 && <TrendingUp size={16} aria-hidden />}
      {variacao < 0 && <TrendingDown size={16} aria-hidden />}
      {texto}
    </p>
  );
}

/** Escreve o valor só na maior barra; os outros ficam na dica. Compara o valor: o índice do Recharts pula os dias zerados. */
function RotuloMaior({ x, y, width, value, maior }: {
  x?: number | string; y?: number | string; width?: number | string; value?: unknown; maior: number;
}) {
  if (Number(value) !== maior || maior <= 0) return null;
  return (
    <text x={Number(x) + Number(width) / 2} y={Number(y) - 7} textAnchor="middle" fontSize={12} fontWeight={500} fill={GRAFICO.texto}>
      {formatarMoeda(Number(value))}
    </text>
  );
}

function Dica({ active, payload, periodo }: {
  active?: boolean; payload?: { payload?: VendasPeriodo["serie"][number] }[]; periodo: PeriodoVendas;
}) {
  const ponto = payload?.[0]?.payload;
  if (!active || !ponto) return null;
  return (
    <div className="rounded-md bg-white px-3 py-2 text-sm shadow-lg ring-1 ring-slate-900/10">
      <p className="text-xs text-slate-500">{rotuloLongo(ponto.inicio, periodo)}</p>
      <p className="font-semibold text-slate-900">{formatarMoeda(ponto.receita)}</p>
      <p className="text-slate-600">{contarVendas(ponto.vendas)}</p>
    </div>
  );
}

function MaisVendidos({ dados }: { dados: VendasPeriodo }) {
  const maior = dados.maisVendidos[0]?.receita ?? 0;
  return (
    <Parte titulo="Mais vendidos" link={{ href: "/dashboard/analise", texto: "Ver análise" }}>
      <ol className="space-y-4">
        {dados.maisVendidos.map((p) => (
          <li key={p.produtoId}>
            <div className="flex items-baseline justify-between gap-4 text-sm">
              <span className="truncate font-medium text-slate-800" title={p.nome}>{p.nome}</span>
              <span className="shrink-0 tabular-nums text-slate-900">{formatarMoeda(p.receita)}</span>
            </div>
            <div className="mt-1.5 flex items-center gap-3">
              <div className="flex-1" aria-hidden>
                <div className="h-2 rounded-r-[3px]" style={{ width: `${(p.receita / maior) * 100}%`, backgroundColor: GRAFICO.azul }} />
              </div>
              <span className="w-16 shrink-0 text-right text-xs tabular-nums text-slate-500">{formatarQuantidade(p.quantidade)} {p.unidade}</span>
            </div>
          </li>
        ))}
      </ol>
    </Parte>
  );
}

function FormasDePagamento({ dados }: { dados: VendasPeriodo }) {
  const usadas = dados.formas.filter((f) => f.receita > 0);
  const total = usadas.reduce((soma, f) => soma + f.receita, 0);
  return (
    <Parte titulo="Como os clientes pagaram">
      <div className="flex h-5 gap-0.5 overflow-hidden rounded-[3px]" aria-hidden>
        {usadas.map((f) => <div key={f.forma} style={{ flexGrow: f.receita / total, flexBasis: 0, backgroundColor: COR_DA_FORMA[f.forma] }} />)}
      </div>
      <ul className="mt-4 divide-y divide-slate-100">
        {usadas.map((f) => (
          <li key={f.forma} className="flex items-center gap-3 py-2.5 text-sm">
            <span className="h-3 w-3 shrink-0 rounded-sm" style={{ backgroundColor: COR_DA_FORMA[f.forma] }} aria-hidden />
            <span className="text-slate-800">{FORMAS[f.forma]}</span>
            <span className="ml-auto tabular-nums text-slate-900">{formatarMoeda(f.receita)}</span>
            <span className="w-10 text-right tabular-nums text-slate-500">{Math.round((f.receita / total) * 100)}%</span>
          </li>
        ))}
      </ul>
    </Parte>
  );
}
