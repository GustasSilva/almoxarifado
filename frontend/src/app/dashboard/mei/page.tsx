"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { AxiosError } from "axios";
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import api from "@/lib/api";
import { baixarArquivo } from "@/lib/baixar";
import { mensagemErro } from "@/lib/erro";
import { formatarData, formatarMoeda } from "@/lib/formato";
import { FaixaMei, PainelMei } from "@/types";
import { ESTADO_TETO, IconeEstado, Medidor, formatarPercentual, nivelCompras, nivelTeto } from "@/components/mei/medidor";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { FileDown } from "lucide-react";

const MESES = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"];
const MESES_LONGOS = ["Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"];

/** Séries do gráfico mensal: cores categóricas 1 e 2, validadas para daltonismo. */
const SERIES = [
  { chave: "receita", nome: "Receita", cor: "#257de0" },
  { chave: "compras", nome: "Compras", cor: "#f47230" },
] as const;

const EXPLICACAO: Record<FaixaMei, string> = {
  NORMAL: "A receita do ano está abaixo de 70% do limite.",
  ATENCAO: "Acompanhe as vendas grandes: o limite chega antes do fim do ano se o ritmo subir.",
  PERTO: "Cada venda agora conta. Passar do limite tira a empresa do MEI.",
  PASSOU: "Até 20% acima do limite: deixa de ser MEI em 1º de janeiro do ano seguinte e paga a diferença de imposto sobre o excesso. Fale com o contador.",
  PASSOU_MUITO: "Mais de 20% acima do limite: o desenquadramento volta a janeiro deste ano (ou à abertura), com os impostos do Simples sobre o ano todo. Fale com o contador já.",
};

const compacto = new Intl.NumberFormat("pt-BR", { notation: "compact", maximumFractionDigits: 1 });

export default function PainelMeiPage() {
  const [ano, setAno] = useState<number | null>(null);
  const { data: painel, isLoading, error } = useQuery<PainelMei>({
    queryKey: ["mei", "painel", ano],
    queryFn: () => api.get("/api/mei/painel", { params: { ano: ano ?? undefined } }).then((r) => r.data),
    placeholderData: (anterior) => anterior,
  });

  if (isLoading) return <Skeleton className="h-96" />;
  if (error || !painel) {
    const status = (error as AxiosError | null)?.response?.status;
    return (
      <div className="rounded-lg border bg-white p-6 shadow-xs text-sm text-slate-600">
        {mensagemErro(error, "Não foi possível montar o painel.")}
        {status === 422 && <> <Link href="/dashboard/empresa" className="text-blue-700 underline">Dados da empresa</Link></>}
      </div>
    );
  }

  const inicio = Number(painel.inicioAtividade.slice(0, 4));
  const anos = Array.from({ length: Math.max(new Date().getFullYear(), painel.ano) - inicio + 2 }, (_, i) => inicio + i);
  const nivel = nivelTeto(painel.faixa);
  const dados = painel.mensal.map((m) => ({ ...m, nome: MESES[m.mes - 1] }));

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="space-y-1">
          <label htmlFor="ano-mei" className="text-sm font-medium">Ano</label>
          <select
            id="ano-mei" className="block border rounded-md px-3 py-2 text-sm bg-white"
            value={painel.ano} onChange={(e) => setAno(Number(e.target.value))}
          >
            {anos.map((a) => <option key={a} value={a}>{a}</option>)}
          </select>
        </div>
        <Button variant="outline" onClick={() => baixarArquivo(`/api/mei/relatorio-anual?ano=${painel.ano}`, `resumo-anual-${painel.ano}.pdf`)}>
          <FileDown size={16} className="mr-2" />Resumo anual para a DASN-Simei (PDF)
        </Button>
      </div>

      {painel.regime !== "MEI" && (
        <p className="rounded-md border border-amber-300 bg-amber-50 px-3 py-2 text-sm text-amber-900">
          O cadastro da empresa não está como MEI: os limites abaixo não se aplicam.
        </p>
      )}

      <section className="rounded-lg border bg-white p-5 shadow-xs space-y-4" aria-labelledby="titulo-teto">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h3 id="titulo-teto" className="text-xs font-medium uppercase tracking-wide text-slate-500">Limite de faturamento do MEI</h3>
            <p className="mt-1 flex items-baseline gap-3">
              <span className="text-5xl font-semibold text-slate-900" data-testid="percentual-teto">{formatarPercentual(painel.percentual)}</span>
              <span className="text-sm text-slate-500">do limite de {painel.ano} usado</span>
            </p>
          </div>
          <p className="flex items-center gap-2 text-sm font-medium text-slate-800" data-testid="estado-teto">
            <IconeEstado nivel={nivel} />{ESTADO_TETO[painel.faixa]}
          </p>
        </div>
        <Medidor percentual={painel.percentual} nivel={nivel} marcas={[70, 90, 100]} rotulo="Limite do MEI usado" alto />
        <p className="text-sm text-slate-600">{EXPLICACAO[painel.faixa]}</p>

        <dl className="grid grid-cols-2 gap-4 border-t pt-4 lg:grid-cols-4">
          <Numero rotulo="Receita no ano" valor={formatarMoeda(painel.receita)} />
          <Numero
            rotulo={painel.anoDeInicio ? `Limite proporcional (${painel.meses} meses)` : "Limite do ano"}
            valor={formatarMoeda(painel.limite)}
            nota={painel.anoDeInicio
              ? `Abriu em ${formatarData(painel.inicioAtividade)}: ${formatarMoeda(painel.limiteAnual)} ÷ 12 × ${painel.meses}.`
              : undefined}
          />
          <Numero
            rotulo={painel.restante >= 0 ? "Falta para o limite" : "Passou do limite"}
            valor={formatarMoeda(Math.abs(painel.restante))}
          />
          {painel.projecao != null && (
            <Numero rotulo="Projeção para o ano" valor={formatarMoeda(painel.projecao)} nota="No ritmo médio dos meses até aqui." />
          )}
        </dl>
        <p className="text-xs text-slate-500">
          Limite de {formatarMoeda(painel.limiteAnual)} por ano ({painel.fonteLimite}).
          {painel.limiteDeOutroAno && " Este ano não está na tabela: vale o último limite conhecido. Confira se a lei mudou."}
          {" "}Receita bruta: vendas faturadas menos devoluções, já com os descontos.
        </p>
      </section>

      <section className="rounded-lg border bg-white p-5 shadow-xs space-y-3" aria-labelledby="titulo-compras">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h3 id="titulo-compras" className="text-xs font-medium uppercase tracking-wide text-slate-500">Compras de mercadoria × receita</h3>
            <p className="mt-1 flex items-baseline gap-3">
              <span className="text-3xl font-semibold text-slate-900" data-testid="percentual-compras">
                {formatarPercentual(painel.percentualCompras)}
              </span>
              <span className="text-sm text-slate-500">{formatarMoeda(painel.compras)} em compras</span>
            </p>
          </div>
          {painel.regraComprasVale ? (
            <p className="flex items-center gap-2 text-sm font-medium text-slate-800">
              <IconeEstado nivel={nivelCompras(painel.faixaCompras)} />
              {painel.faixaCompras === "NORMAL" ? "Abaixo de 70% da receita"
                : painel.faixaCompras === "ATENCAO" ? "Chegando aos 80% da receita" : "Acima de 80% da receita"}
            </p>
          ) : (
            <p className="text-sm text-slate-500">Não vale no ano de abertura.</p>
          )}
        </div>
        {painel.percentualCompras != null && (
          <Medidor
            percentual={painel.percentualCompras} nivel={painel.regraComprasVale ? nivelCompras(painel.faixaCompras) : "normal"}
            marcas={[80]} maximo={120} rotulo="Compras sobre a receita"
          />
        )}
        <p className="text-sm text-slate-600">
          Compras acima de 80% da receita no ano podem tirar a empresa do Simples (LC 123/2006, art. 29), a não ser que o
          aumento de estoque seja justificado. Conta a partir do segundo ano. Entram as notas de compra pela data de emissão
          e as compras lançadas à mão.
        </p>
      </section>

      <section className="rounded-lg border bg-white p-5 shadow-xs space-y-3" aria-labelledby="titulo-mensal">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h3 id="titulo-mensal" className="text-xs font-medium uppercase tracking-wide text-slate-500">Mês a mês</h3>
          <ul className="flex gap-4 text-sm text-slate-600" aria-label="Legenda">
            {SERIES.map((s) => (
              <li key={s.chave} className="flex items-center gap-1.5">
                <span className="inline-block h-2.5 w-2.5 rounded-sm" style={{ backgroundColor: s.cor }} aria-hidden />{s.nome}
              </li>
            ))}
          </ul>
        </div>
        <div className="h-64" role="img" aria-label="Receita e compras de cada mês; os valores estão na tabela abaixo">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={dados} barGap={2} barCategoryGap="25%" margin={{ top: 8, right: 8, bottom: 0, left: 0 }}>
              <CartesianGrid vertical={false} stroke="#e7e7e7" />
              <XAxis dataKey="nome" tick={{ fontSize: 12, fill: "#666666" }} axisLine={{ stroke: "#c2c2c2" }} tickLine={false} />
              <YAxis
                width={56} tick={{ fontSize: 12, fill: "#666666" }} axisLine={false} tickLine={false}
                tickFormatter={(v: number) => (Math.abs(v) >= 10000 ? compacto.format(v) : v.toLocaleString("pt-BR"))}
              />
              <Tooltip cursor={{ fill: "#f5f5f5" }} content={<DicaMes />} />
              {SERIES.map((s) => (
                <Bar key={s.chave} dataKey={s.chave} name={s.nome} fill={s.cor} maxBarSize={24} radius={[4, 4, 0, 0]} />
              ))}
            </BarChart>
          </ResponsiveContainer>
        </div>

        <div className="rounded-md border">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Mês</TableHead>
                <TableHead className="text-right">Sem documento fiscal</TableHead>
                <TableHead className="text-right">Com documento fiscal</TableHead>
                <TableHead className="text-right">Devoluções</TableHead>
                <TableHead className="text-right">Receita</TableHead>
                <TableHead className="text-right">Compras</TableHead>
                <TableHead />
              </TableRow>
            </TableHeader>
            <TableBody>
              {painel.mensal.map((m) => {
                const antes = painel.anoDeInicio && m.mes < painel.mesInicial;
                return (
                  <TableRow key={m.mes} className={antes ? "text-slate-400" : ""}>
                    <TableCell>{MESES_LONGOS[m.mes - 1]}{antes && <span className="ml-1 text-xs">(antes da abertura)</span>}</TableCell>
                    <TableCell className="text-right font-mono tabular-nums">{formatarMoeda(m.semDocumento)}</TableCell>
                    <TableCell className="text-right font-mono tabular-nums">{formatarMoeda(m.comDocumento)}</TableCell>
                    <TableCell className="text-right font-mono tabular-nums">{m.devolucoes > 0 ? formatarMoeda(m.devolucoes) : ""}</TableCell>
                    <TableCell className="text-right font-mono tabular-nums font-medium">{formatarMoeda(m.receita)}</TableCell>
                    <TableCell className="text-right font-mono tabular-nums">{formatarMoeda(m.compras)}</TableCell>
                    <TableCell className="text-right">
                      {!antes && (
                        <Button
                          variant="ghost" size="sm" className="h-7" aria-label={`Relatório mensal de ${MESES_LONGOS[m.mes - 1]}`}
                          onClick={() => baixarArquivo(`/api/mei/relatorio-mensal?ano=${painel.ano}&mes=${m.mes}`,
                            `relatorio-mensal-${painel.ano}-${String(m.mes).padStart(2, "0")}.pdf`)}
                        >
                          <FileDown size={14} className="mr-1" />Relatório
                        </Button>
                      )}
                    </TableCell>
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
        </div>
        <p className="text-xs text-slate-500">
          O relatório mensal segue o modelo do Anexo X da Resolução CGSN 140/2018. Guarde-o com as notas de compra e de venda do mês.
        </p>
      </section>
    </div>
  );
}

function Numero({ rotulo, valor, nota }: { rotulo: string; valor: string; nota?: string }) {
  return (
    <div>
      <dt className="text-xs text-slate-500">{rotulo}</dt>
      <dd className="mt-0.5 text-xl font-semibold text-slate-800">{valor}</dd>
      {nota && <dd className="text-xs text-slate-500">{nota}</dd>}
    </div>
  );
}

/** Dica do mês: o valor primeiro, a série depois, com a marca da cor ao lado. */
function DicaMes({ active, payload, label }: {
  active?: boolean;
  payload?: { dataKey?: string | number; value?: number }[];
  label?: string;
}) {
  if (!active || !payload?.length) return null;
  return (
    <div className="rounded-md border bg-white px-3 py-2 text-sm shadow-sm">
      <p className="mb-1 text-xs text-slate-500">{label}</p>
      {SERIES.map((s) => {
        const item = payload.find((p) => p.dataKey === s.chave);
        return (
          <p key={s.chave} className="flex items-center gap-2">
            <span className="inline-block h-0.5 w-3" style={{ backgroundColor: s.cor }} aria-hidden />
            <strong className="font-mono tabular-nums">{formatarMoeda(item?.value ?? 0)}</strong>
            <span className="text-slate-500">{s.nome}</span>
          </p>
        );
      })}
    </div>
  );
}
