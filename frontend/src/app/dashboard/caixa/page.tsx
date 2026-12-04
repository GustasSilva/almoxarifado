"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import Link from "next/link";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarDataHora, formatarMoeda } from "@/lib/formato";
import { Caixa, MeioPagamento, Page } from "@/types";
import { MEIOS, TIPOS_MOVIMENTO, useCaixaAtual } from "@/components/financeiro/rotulos";
import { numero } from "@/components/venda/itens-venda";
import { Confirmacao } from "@/components/venda/confirmacao";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { ArrowDownToLine, ArrowUpFromLine, Lock, LockOpen } from "lucide-react";

type Acao = "abrir" | "suprimento" | "sangria" | "fechar" | null;

const TITULOS: Record<Exclude<Acao, null>, string> = {
  abrir: "Abrir o caixa",
  suprimento: "Suprimento",
  sangria: "Sangria",
  fechar: "Fechar o caixa",
};

/** Abertura, movimentos do dia e fechamento com a conferência do dinheiro da gaveta. */
export default function CaixaPage() {
  const qc = useQueryClient();
  const { data: caixa, isLoading } = useCaixaAtual();
  const [acao, setAcao] = useState<Acao>(null);
  const [valor, setValor] = useState("");
  const [texto, setTexto] = useState("");
  const [pagina, setPagina] = useState(0);

  const { data: fechados } = useQuery<Page<Caixa>>({
    queryKey: ["caixa", "fechados", pagina],
    queryFn: () => api.get("/api/caixa/fechados", { params: { page: pagina, size: 10 } }).then((r) => r.data),
  });

  const valorNumero = numero(valor);
  const valorValido = Number.isFinite(valorNumero) && valorNumero >= 0 && (acao === "abrir" || acao === "fechar" || valorNumero > 0);

  const executar = useMutation({
    mutationFn: async () => {
      const rotas = {
        abrir: ["/api/caixa/abrir", { valorInicial: valorNumero }],
        suprimento: ["/api/caixa/suprimento", { valor: valorNumero, descricao: texto.trim() || null }],
        sangria: ["/api/caixa/sangria", { valor: valorNumero, descricao: texto.trim() || null }],
        fechar: ["/api/caixa/fechar", { valorContado: valorNumero, observacao: texto.trim() || null }],
      } as const;
      const [url, corpo] = rotas[acao!];
      return (await api.post<Caixa>(url, corpo)).data;
    },
    onSuccess: (c) => {
      toast.success(acao === "abrir" ? "Caixa aberto" : acao === "fechar" ? "Caixa fechado" : "Lançado no caixa");
      qc.setQueryData(["caixa", "atual"], c.status === "ABERTO" ? c : null);
      qc.invalidateQueries({ queryKey: ["caixa", "fechados"] });
      setAcao(null);
    },
    onError: (e) => toast.error(mensagemErro(e, "Não foi possível lançar")),
  });

  function abrirDialogo(a: Exclude<Acao, null>) {
    setValor("");
    setTexto("");
    setAcao(a);
  }

  if (isLoading) return <Skeleton className="h-64" />;

  const diferencaPrevista = caixa && acao === "fechar" && Number.isFinite(valorNumero) ? valorNumero - caixa.dinheiroEsperado : null;

  return (
    <div className="space-y-6">
      {!caixa ? (
        <div className="rounded-lg border bg-white p-6 shadow-xs flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <Lock className="text-slate-400" />
            <div>
              <p className="font-semibold text-slate-800">Caixa fechado</p>
              <p className="text-sm text-slate-500">Venda à vista, recebimento no balcão e devolução em dinheiro pedem o caixa aberto.</p>
            </div>
          </div>
          <Button className="bg-blue-700 hover:bg-blue-800" onClick={() => abrirDialogo("abrir")}>
            <LockOpen size={16} className="mr-2" />Abrir caixa
          </Button>
        </div>
      ) : (
        <>
          <div className="rounded-lg border bg-white p-5 shadow-xs space-y-4">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Dinheiro na gaveta</p>
                <p className="text-4xl font-semibold text-slate-900 mt-1" data-testid="dinheiro-gaveta">{formatarMoeda(caixa.dinheiroEsperado)}</p>
                <p className="text-sm text-slate-500 mt-1">
                  Aberto {formatarDataHora(caixa.abertoEm)} por {caixa.abertoPor}, com {formatarMoeda(caixa.valorInicial)} de troco.
                </p>
              </div>
              <div className="flex flex-wrap gap-2">
                <Button variant="outline" onClick={() => abrirDialogo("suprimento")}>
                  <ArrowDownToLine size={16} className="mr-2" />Suprimento
                </Button>
                <Button variant="outline" onClick={() => abrirDialogo("sangria")}>
                  <ArrowUpFromLine size={16} className="mr-2" />Sangria
                </Button>
                <Button className="bg-blue-700 hover:bg-blue-800" onClick={() => abrirDialogo("fechar")}>
                  <Lock size={16} className="mr-2" />Fechar caixa
                </Button>
              </div>
            </div>
            <dl className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6 text-sm">
              {(Object.keys(MEIOS) as MeioPagamento[]).map((m) => (
                <div key={m} className="rounded-md bg-slate-50 px-3 py-2">
                  <dt className="text-slate-500">{MEIOS[m]}</dt>
                  <dd className="font-mono font-medium text-slate-800">{formatarMoeda(caixa.totalPorMeio[m] ?? 0)}</dd>
                </div>
              ))}
            </dl>
          </div>

          <div className="rounded-lg border bg-white shadow-xs">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Hora</TableHead>
                  <TableHead>Tipo</TableHead>
                  <TableHead>Descrição</TableHead>
                  <TableHead>Meio</TableHead>
                  <TableHead className="text-right">Valor</TableHead>
                  <TableHead>Por</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {caixa.movimentos.length === 0 && (
                  <TableRow><TableCell colSpan={6} className="text-center py-8 text-slate-400">Nenhum movimento ainda.</TableCell></TableRow>
                )}
                {caixa.movimentos.map((m) => (
                  <TableRow key={m.id}>
                    <TableCell className="text-sm text-slate-500">{formatarDataHora(m.criadoEm)}</TableCell>
                    <TableCell>{TIPOS_MOVIMENTO[m.tipo]}</TableCell>
                    <TableCell className="whitespace-normal">
                      {m.vendaId
                        ? <Link href={`/dashboard/vendas/${m.vendaId}`} className="text-blue-700 hover:underline">{m.descricao}</Link>
                        : m.descricao}
                    </TableCell>
                    <TableCell>{MEIOS[m.meio]}</TableCell>
                    <TableCell className={`text-right font-mono ${m.valor < 0 ? "text-red-700" : ""}`}>{formatarMoeda(m.valor)}</TableCell>
                    <TableCell className="text-sm text-slate-500">{m.usuario}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </>
      )}

      <div className="space-y-2">
        <h3 className="text-sm font-semibold uppercase tracking-wide text-slate-600">Caixas fechados</h3>
        <div className="rounded-lg border bg-white shadow-xs">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Aberto</TableHead>
                <TableHead>Fechado</TableHead>
                <TableHead className="text-right">Esperado</TableHead>
                <TableHead className="text-right">Contado</TableHead>
                <TableHead className="text-right">Diferença</TableHead>
                <TableHead>Observação</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {fechados?.content.length === 0 && (
                <TableRow><TableCell colSpan={6} className="text-center py-6 text-slate-400">Nenhum caixa fechado.</TableCell></TableRow>
              )}
              {fechados?.content.map((c) => (
                <TableRow key={c.id}>
                  <TableCell className="text-sm">{formatarDataHora(c.abertoEm)} · {c.abertoPor}</TableCell>
                  <TableCell className="text-sm">{formatarDataHora(c.fechadoEm)} · {c.fechadoPor}</TableCell>
                  <TableCell className="text-right font-mono">{formatarMoeda(c.dinheiroEsperado)}</TableCell>
                  <TableCell className="text-right font-mono">{formatarMoeda(c.valorContado)}</TableCell>
                  <TableCell className={`text-right font-mono ${(c.diferenca ?? 0) < 0 ? "text-red-700" : (c.diferenca ?? 0) > 0 ? "text-amber-700" : ""}`}>
                    {(c.diferenca ?? 0) === 0 ? "Bateu" : formatarMoeda(c.diferenca)}
                  </TableCell>
                  <TableCell className="whitespace-normal text-sm text-slate-500">{c.observacao ?? ""}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>
        {fechados && fechados.totalPages > 1 && (
          <div className="flex justify-end gap-2">
            <Button variant="outline" size="sm" onClick={() => setPagina((p) => p - 1)} disabled={pagina === 0}>Anterior</Button>
            <Button variant="outline" size="sm" onClick={() => setPagina((p) => p + 1)} disabled={pagina >= fechados.totalPages - 1}>Próxima</Button>
          </div>
        )}
      </div>

      <Confirmacao
        aberto={acao != null}
        titulo={acao ? TITULOS[acao] : ""}
        descricao={acao === "fechar" ? "Conte o dinheiro da gaveta e informe o total. PIX e cartão não entram na contagem." : undefined}
        acao={acao ? TITULOS[acao] : ""}
        ocupado={!valorValido || executar.isPending}
        onConfirmar={() => executar.mutate()}
        onFechar={() => setAcao(null)}
      >
        <div className="space-y-3">
          <div className="space-y-1">
            <Label htmlFor="valor-caixa">
              {acao === "abrir" ? "Troco inicial (R$)" : acao === "fechar" ? "Dinheiro contado (R$)" : "Valor (R$)"}
            </Label>
            <Input id="valor-caixa" inputMode="decimal" placeholder="0,00" autoFocus value={valor} onChange={(e) => setValor(e.target.value)} />
            {acao === "sangria" && caixa && (
              <p className="text-xs text-slate-500">Na gaveta: {formatarMoeda(caixa.dinheiroEsperado)}.</p>
            )}
            {diferencaPrevista != null && caixa && (
              <p className={`text-sm ${Math.abs(diferencaPrevista) < 0.005 ? "text-emerald-700" : "text-amber-800"}`}>
                Esperado {formatarMoeda(caixa.dinheiroEsperado)}.{" "}
                {Math.abs(diferencaPrevista) < 0.005 ? "Bate." : diferencaPrevista < 0
                  ? `Faltam ${formatarMoeda(-diferencaPrevista)}.` : `Sobram ${formatarMoeda(diferencaPrevista)}.`}
              </p>
            )}
          </div>
          {acao !== "abrir" && (
            <div className="space-y-1">
              <Label htmlFor="texto-caixa">{acao === "fechar" ? "Observação" : "Descrição"}</Label>
              <Input
                id="texto-caixa" maxLength={acao === "fechar" ? 300 : 200}
                placeholder={acao === "sangria" ? "Depósito no banco, cofre..." : acao === "suprimento" ? "Troco trazido do banco..." : ""}
                value={texto} onChange={(e) => setTexto(e.target.value)}
              />
            </div>
          )}
        </div>
      </Confirmacao>
    </div>
  );
}
