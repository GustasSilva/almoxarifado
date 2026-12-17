"use client";

import { Suspense, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarData, formatarDataHora, formatarMoeda } from "@/lib/formato";
import { Cliente, Fornecedor, MeioPagamento, Page, ResumoTitulos, TipoTitulo, Titulo } from "@/types";
import { MEIOS, StatusTituloBadge, rotuloParcela, useCaixaAtual } from "@/components/financeiro/rotulos";
import { numero, paraCampo } from "@/components/venda/itens-venda";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Plus, Undo2 } from "lucide-react";

const SITUACOES = [
  ["ABERTOS", "Em aberto"],
  ["VENCIDOS", "Vencidas"],
  ["PAGOS", "Pagas"],
  ["CANCELADOS", "Canceladas"],
  ["", "Todas"],
] as const;

/** "Venda nº 12, parcela 2/3": a conta dita por extenso. */
const nomeConta = (t: Titulo) => t.descricao + (rotuloParcela(t) && `, parcela ${rotuloParcela(t)}`);

const hoje = () => new Date().toLocaleDateString("sv-SE");

export default function ContasPage() {
  return (
    <Suspense>
      <Contas />
    </Suspense>
  );
}

/** Contas a receber (parcelas das vendas a prazo) e a pagar (duplicatas das compras e despesas). */
function Contas() {
  const params = useSearchParams();
  const [tipo, setTipo] = useState<TipoTitulo>(params.get("tipo") === "PAGAR" ? "PAGAR" : "RECEBER");
  const [situacao, setSituacao] = useState<string>(params.get("situacao") ?? "ABERTOS");
  const [busca, setBusca] = useState("");
  const [pagina, setPagina] = useState(0);
  const [aberto, setAberto] = useState<{ titulo: Titulo; pagando: boolean } | null>(null);
  const [nova, setNova] = useState(false);

  const { data, isLoading } = useQuery<Page<Titulo>>({
    queryKey: ["titulos", tipo, situacao, busca, pagina],
    queryFn: () => api.get("/api/titulos", {
      params: { tipo, situacao: situacao || undefined, busca: busca.trim() || undefined, page: pagina, size: 30 },
    }).then((r) => r.data),
  });
  const { data: resumo } = useQuery<ResumoTitulos>({
    queryKey: ["titulos", "resumo", tipo],
    queryFn: () => api.get("/api/titulos/resumo", { params: { tipo } }).then((r) => r.data),
  });

  const receber = tipo === "RECEBER";

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="inline-flex rounded-lg border bg-white p-1 shadow-xs" role="group" aria-label="Tipo de conta">
          {(["RECEBER", "PAGAR"] as TipoTitulo[]).map((t) => (
            <button
              key={t} type="button" aria-pressed={tipo === t}
              className={`rounded-md px-4 py-1.5 text-sm ${tipo === t ? "bg-blue-700 text-white" : "text-slate-600 hover:bg-slate-100"}`}
              onClick={() => { setTipo(t); setPagina(0); }}
            >
              {t === "RECEBER" ? "A receber" : "A pagar"}
            </button>
          ))}
        </div>
        <Button variant="outline" onClick={() => setNova(true)}>
          <Plus size={16} className="mr-2" />Nova conta {receber ? "a receber" : "a pagar"}
        </Button>
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <Resumo rotulo="Em aberto" valor={resumo?.emAberto} />
        <Resumo rotulo="Vencido" valor={resumo?.vencido} alerta={(resumo?.vencido ?? 0) > 0} />
        <Resumo rotulo="Vence nos próximos 7 dias" valor={resumo?.venceEm7Dias} />
      </div>

      <div className="flex flex-wrap items-end gap-3">
        <div className="space-y-1">
          <Label htmlFor="situacao">Situação</Label>
          <select
            id="situacao" className="border rounded-md px-3 py-2 text-sm bg-white"
            value={situacao} onChange={(e) => { setSituacao(e.target.value); setPagina(0); }}
          >
            {SITUACOES.map(([v, r]) => <option key={v} value={v}>{r}</option>)}
          </select>
        </div>
        <div className="space-y-1 grow max-w-sm">
          <Label htmlFor="busca-contas">Buscar</Label>
          <Input
            id="busca-contas" placeholder={receber ? "Cliente, descrição ou documento" : "Fornecedor, descrição ou documento"}
            value={busca} onChange={(e) => { setBusca(e.target.value); setPagina(0); }}
          />
        </div>
      </div>

      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Vencimento</TableHead>
              <TableHead>Descrição</TableHead>
              <TableHead>{receber ? "Cliente" : "Fornecedor"}</TableHead>
              <TableHead className="text-right">Valor</TableHead>
              <TableHead className="text-right">Saldo</TableHead>
              <TableHead>Situação</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>}
            {data?.content.length === 0 && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Nenhuma conta nesta situação.</TableCell></TableRow>
            )}
            {data?.content.map((t) => (
              <TableRow key={t.id} className="cursor-pointer" onClick={() => setAberto({ titulo: t, pagando: false })}>
                <TableCell className="font-mono text-sm">{formatarData(t.vencimento)}</TableCell>
                <TableCell className="whitespace-normal">
                  {t.descricao}
                  {rotuloParcela(t) && <span className="ml-2 text-xs text-slate-500">parcela {rotuloParcela(t)}</span>}
                  {t.documento && <span className="ml-2 text-xs text-slate-500">doc. {t.documento}</span>}
                </TableCell>
                <TableCell className="whitespace-normal">{(receber ? t.clienteNome : t.fornecedorNome) ?? "—"}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(t.valor)}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(t.saldo)}</TableCell>
                <TableCell><StatusTituloBadge titulo={t} /></TableCell>
                <TableCell className="text-right">
                  {t.status === "ABERTO" && (
                    <Button
                      variant="outline" size="sm" className="text-blue-700 hover:text-blue-800"
                      aria-label={`${receber ? "Receber" : "Pagar"} ${nomeConta(t)}`}
                      onClick={(e) => { e.stopPropagation(); setAberto({ titulo: t, pagando: true }); }}
                    >
                      {receber ? "Receber" : "Pagar"}
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>

      {data && data.totalPages > 1 && (
        <div className="flex justify-end gap-2">
          <Button variant="outline" size="sm" onClick={() => setPagina((p) => p - 1)} disabled={pagina === 0}>Anterior</Button>
          <span className="text-sm text-slate-500 self-center">Página {pagina + 1} de {data.totalPages}</span>
          <Button variant="outline" size="sm" onClick={() => setPagina((p) => p + 1)} disabled={pagina >= data.totalPages - 1}>Próxima</Button>
        </div>
      )}

      {aberto && (
        <DetalheTitulo key={aberto.titulo.id} inicial={aberto.titulo} pagandoInicial={aberto.pagando} onFechar={() => setAberto(null)} />
      )}
      {nova && (
        <FormTitulo
          tipo={tipo} onFechar={() => setNova(false)}
          onPagar={(titulo) => { setNova(false); setAberto({ titulo, pagando: true }); }}
        />
      )}
    </div>
  );
}

function Resumo({ rotulo, valor, alerta = false }: { rotulo: string; valor?: number; alerta?: boolean }) {
  return (
    <div className="rounded-lg border bg-white p-4 shadow-xs">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{rotulo}</p>
      <p className={`mt-1 text-2xl font-semibold ${alerta ? "text-red-700" : "text-slate-800"}`}>{formatarMoeda(valor ?? 0)}</p>
    </div>
  );
}

function useAtualizarContas() {
  const qc = useQueryClient();
  return () => {
    qc.invalidateQueries({ queryKey: ["titulos"] });
    qc.invalidateQueries({ queryKey: ["caixa"] });
    qc.invalidateQueries({ queryKey: ["dashboard"] });
  };
}

/** A conta com os pagamentos: pagar, estornar, cancelar ou mudar o vencimento. */
function DetalheTitulo({ inicial, pagandoInicial, onFechar }: { inicial: Titulo; pagandoInicial: boolean; onFechar: () => void }) {
  const atualizar = useAtualizarContas();
  const { data: caixa } = useCaixaAtual();
  const [titulo, setTitulo] = useState(inicial);
  const [pagando, setPagando] = useState(pagandoInicial);
  const [data, setData] = useState(hoje());
  const [valor, setValor] = useState(paraCampo(inicial.saldo, "preco"));
  const [juros, setJuros] = useState("");
  const [desconto, setDesconto] = useState("");
  const [meio, setMeio] = useState<MeioPagamento>(inicial.tipo === "PAGAR" ? "BOLETO" : "DINHEIRO");
  const [vencimento, setVencimento] = useState(inicial.vencimento);
  const receber = titulo.tipo === "RECEBER";

  const acao = useMutation({
    mutationFn: async (pedido: () => Promise<{ data: Titulo }>) => (await pedido()).data,
    onSuccess: (t) => {
      setTitulo(t);
      setPagando(false);
      setValor(paraCampo(t.saldo, "preco"));
      atualizar();
      toast.success("Conta atualizada");
    },
    onError: (e) => toast.error(mensagemErro(e, "Não foi possível concluir")),
  });

  const valorNumero = numero(valor);
  const jurosNumero = juros.trim() === "" ? 0 : numero(juros);
  const descontoNumero = desconto.trim() === "" ? 0 : numero(desconto);
  const pagamentoValido = [valorNumero, jurosNumero, descontoNumero].every((v) => Number.isFinite(v) && v >= 0)
    && valorNumero + descontoNumero > 0 && valorNumero + descontoNumero <= titulo.saldo + 0.001;
  const passaPeloCaixa = receber ? meio !== "BOLETO" && meio !== "TRANSFERENCIA" : meio === "DINHEIRO";
  const semBaixaAtiva = !titulo.baixas.some((b) => !b.estornadaEm);

  function pagar() {
    acao.mutate(() => api.post(`/api/titulos/${titulo.id}/baixas`, {
      data, valor: valorNumero, juros: jurosNumero, desconto: descontoNumero, meio,
    }));
  }

  function mudarVencimento() {
    acao.mutate(() => api.put(`/api/titulos/${titulo.id}`, {
      tipo: titulo.tipo, descricao: titulo.descricao, clienteId: titulo.clienteId, fornecedorId: titulo.fornecedorId,
      documento: titulo.documento, vencimento, valor: titulo.valor,
    }));
  }

  return (
    <Dialog open onOpenChange={(a) => !a && onFechar()}>
      <DialogContent className="sm:max-w-2xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle>
            {titulo.descricao}{rotuloParcela(titulo) && ` · parcela ${rotuloParcela(titulo)}`}
          </DialogTitle>
          <DialogDescription>
            {receber ? "A receber" : "A pagar"}{(titulo.clienteNome ?? titulo.fornecedorNome) && ` · ${titulo.clienteNome ?? titulo.fornecedorNome}`}
            {titulo.documento && ` · doc. ${titulo.documento}`}
          </DialogDescription>
        </DialogHeader>

        <dl className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
          <div><dt className="text-slate-500">Vencimento</dt><dd className="font-medium">{formatarData(titulo.vencimento)}</dd></div>
          <div><dt className="text-slate-500">Valor</dt><dd className="font-mono">{formatarMoeda(titulo.valor)}</dd></div>
          <div><dt className="text-slate-500">Saldo</dt><dd className="font-mono font-semibold" data-testid="saldo-conta">{formatarMoeda(titulo.saldo)}</dd></div>
          <div><dt className="text-slate-500">Situação</dt><dd><StatusTituloBadge titulo={titulo} /></dd></div>
        </dl>
        <p className="text-xs text-slate-500">
          Lançada em {formatarData(titulo.emissao)} por {titulo.criadoPor}.
          {titulo.vendaId && <> Da <Link className="text-blue-700 hover:underline" href={`/dashboard/vendas/${titulo.vendaId}`}>venda</Link>.</>}
          {titulo.notaEntradaId && <> Da <Link className="text-blue-700 hover:underline" href={`/dashboard/entradas/${titulo.notaEntradaId}`}>nota de compra</Link>.</>}
        </p>

        {titulo.baixas.length > 0 && (
          <div className="rounded-md border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Data</TableHead>
                  <TableHead>Como</TableHead>
                  <TableHead className="text-right">Valor</TableHead>
                  <TableHead className="text-right">Juros / desconto</TableHead>
                  <TableHead />
                </TableRow>
              </TableHeader>
              <TableBody>
                {titulo.baixas.map((b) => (
                  <TableRow key={b.id} className={b.estornadaEm ? "text-slate-400 line-through" : ""}>
                    <TableCell className="text-sm">{formatarData(b.data)}</TableCell>
                    <TableCell className="text-sm whitespace-normal">
                      {b.tipo === "DEVOLUCAO" ? "Devolução de mercadoria" : MEIOS[b.meio!]} · {b.usuario}
                    </TableCell>
                    <TableCell className="text-right font-mono">{formatarMoeda(b.valor)}</TableCell>
                    <TableCell className="text-right font-mono text-sm">
                      {b.juros > 0 && `+${formatarMoeda(b.juros)}`} {b.desconto > 0 && `−${formatarMoeda(b.desconto)}`}
                    </TableCell>
                    <TableCell className="text-right">
                      {!b.estornadaEm && b.tipo === "PAGAMENTO" && (
                        <Button
                          variant="ghost" size="sm" disabled={acao.isPending}
                          onClick={() => acao.mutate(() => api.post(`/api/titulos/${titulo.id}/baixas/${b.id}/estornar`))}
                        >
                          <Undo2 size={14} className="mr-1" />Estornar
                        </Button>
                      )}
                      {b.estornadaEm && <span className="text-xs no-underline">estornado {formatarDataHora(b.estornadaEm)}</span>}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        )}

        {pagando && (
          <div className="rounded-md border bg-slate-50 p-3 space-y-3">
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
              <div className="space-y-1">
                <Label htmlFor="data-pg">Data</Label>
                <Input id="data-pg" type="date" max={hoje()} value={data} onChange={(e) => setData(e.target.value)} />
              </div>
              <div className="space-y-1">
                <Label htmlFor="valor-pg">Valor (R$)</Label>
                <Input id="valor-pg" inputMode="decimal" value={valor} onChange={(e) => setValor(e.target.value)} />
              </div>
              <div className="space-y-1">
                <Label htmlFor="juros-pg">Juros (R$)</Label>
                <Input id="juros-pg" inputMode="decimal" placeholder="0,00" value={juros} onChange={(e) => setJuros(e.target.value)} />
              </div>
              <div className="space-y-1">
                <Label htmlFor="desconto-pg">Desconto (R$)</Label>
                <Input id="desconto-pg" inputMode="decimal" placeholder="0,00" value={desconto} onChange={(e) => setDesconto(e.target.value)} />
              </div>
              <div className="space-y-1">
                <Label htmlFor="meio-pg">Meio</Label>
                <select id="meio-pg" className="w-full border rounded-md px-3 py-2 text-sm bg-white" value={meio}
                        onChange={(e) => setMeio(e.target.value as MeioPagamento)}>
                  {(Object.keys(MEIOS) as MeioPagamento[]).map((m) => <option key={m} value={m}>{MEIOS[m]}</option>)}
                </select>
              </div>
            </div>
            <p className="text-xs text-slate-600">
              {passaPeloCaixa
                ? receber ? "Entra no caixa do balcão." : "Sai do dinheiro da gaveta."
                : "Não passa pelo caixa: fica no banco."}
              {passaPeloCaixa && !caixa && <span className="ml-1 text-amber-800">O caixa está fechado: abra antes.</span>}
              {" "}Pagou menos que o saldo? A conta fica em aberto com o resto.
            </p>
            <div className="flex justify-end gap-2">
              <Button variant="outline" onClick={() => setPagando(false)}>Voltar</Button>
              <Button className="bg-blue-700 hover:bg-blue-800" disabled={!pagamentoValido || acao.isPending} onClick={pagar}>
                Confirmar {receber ? "recebimento" : "pagamento"}
              </Button>
            </div>
          </div>
        )}

        {titulo.status === "ABERTO" && semBaixaAtiva && !pagando && (
          <div className="flex flex-wrap items-end gap-2">
            <div className="space-y-1">
              <Label htmlFor="novo-venc">Vencimento</Label>
              <Input id="novo-venc" type="date" value={vencimento} onChange={(e) => setVencimento(e.target.value)} />
            </div>
            <Button variant="outline" disabled={vencimento === titulo.vencimento || !vencimento || acao.isPending} onClick={mudarVencimento}>
              Mudar vencimento
            </Button>
          </div>
        )}

        {titulo.status === "ABERTO" && !pagando && (
          <DialogFooter>
            {semBaixaAtiva && !titulo.vendaId && (
              <Button variant="outline" className="text-red-700" disabled={acao.isPending}
                      onClick={() => acao.mutate(() => api.post(`/api/titulos/${titulo.id}/cancelar`))}>
                Cancelar conta
              </Button>
            )}
            <Button className="bg-blue-700 hover:bg-blue-800" onClick={() => setPagando(true)}>
              {receber ? "Receber" : "Pagar"}
            </Button>
          </DialogFooter>
        )}
      </DialogContent>
    </Dialog>
  );
}

/** Conta lançada à mão: aluguel, DAS, energia, ou um valor a receber fora das vendas. */
function FormTitulo({ tipo, onFechar, onPagar }: { tipo: TipoTitulo; onFechar: () => void; onPagar: (t: Titulo) => void }) {
  const atualizar = useAtualizarContas();
  const [descricao, setDescricao] = useState("");
  const [documento, setDocumento] = useState("");
  const [vencimento, setVencimento] = useState(hoje());
  const [valor, setValor] = useState("");
  const [pessoa, setPessoa] = useState("");
  const receber = tipo === "RECEBER";

  const { data: clientes } = useQuery<Page<Cliente>>({
    queryKey: ["clientes-todos"],
    queryFn: () => api.get("/api/clientes?size=2000&sort=nome").then((r) => r.data),
    enabled: receber,
  });
  const { data: fornecedores } = useQuery<Page<Fornecedor>>({
    queryKey: ["fornecedores-todos"],
    queryFn: () => api.get("/api/fornecedores?size=2000&sort=razaoSocial").then((r) => r.data),
    enabled: !receber,
  });

  const opcoes = receber
    ? (clientes?.content ?? []).filter((c) => c.ativo).map((c) => [c.id, c.nome] as const)
    : (fornecedores?.content ?? []).filter((f) => f.ativo !== false).map((f) => [f.id, f.razaoSocial] as const);
  const nomePessoa = opcoes.find(([id]) => String(id) === pessoa)?.[1];

  // Quem já deve não precisa de conta nova: o pagamento é dado na conta que existe
  const { data: emAberto } = useQuery<Titulo[]>({
    queryKey: ["titulos", "da-pessoa", tipo, pessoa],
    queryFn: () => api.get<Page<Titulo>>("/api/titulos", {
      params: { tipo, situacao: "ABERTOS", busca: nomePessoa, size: 100 },
    }).then((r) => r.data.content.filter((t) => String(receber ? t.clienteId : t.fornecedorId) === pessoa)),
    enabled: !!nomePessoa,
  });

  const criar = useMutation({
    mutationFn: () => api.post("/api/titulos", {
      tipo, descricao: descricao.trim(), documento: documento.trim() || null, vencimento, valor: numero(valor),
      clienteId: receber && pessoa ? Number(pessoa) : null,
      fornecedorId: !receber && pessoa ? Number(pessoa) : null,
    }),
    onSuccess: () => {
      toast.success("Conta lançada");
      atualizar();
      onFechar();
    },
    onError: (e) => toast.error(mensagemErro(e)),
  });

  const valido = descricao.trim() !== "" && !!vencimento && Number.isFinite(numero(valor)) && numero(valor) > 0;

  const campoPessoa = (
    <div className="space-y-1 col-span-2">
      <Label htmlFor="pessoa-conta">{receber ? "Cliente" : "Fornecedor"} (opcional)</Label>
      <select id="pessoa-conta" className="w-full border rounded-md px-3 py-2 text-sm bg-white" value={pessoa}
              onChange={(e) => setPessoa(e.target.value)}>
        <option value="">—</option>
        {opcoes.map(([id, nome]) => <option key={id} value={id}>{nome}</option>)}
      </select>
      {emAberto && emAberto.length > 0 && (
        <div role="status" className="mt-2 rounded-md border border-amber-300 bg-amber-50 p-3 text-sm text-amber-900">
          <p className="font-medium">
            {nomePessoa} já tem {emAberto.length === 1 ? "uma conta" : `${emAberto.length} contas`} em aberto.
          </p>
          <p>Se {receber ? "o cliente veio pagar" : "é para pagar uma delas"}, não lance outra: {receber ? "receba" : "pague"} por aqui.</p>
          <ul className="mt-2 max-h-40 space-y-1 overflow-y-auto">
            {emAberto.map((t) => (
              <li key={t.id} className="flex items-center justify-between gap-3">
                <span>
                  {nomeConta(t)}: {formatarMoeda(t.saldo)},
                  {" "}{t.vencido ? "venceu" : "vence"} em {formatarData(t.vencimento)}
                </span>
                <Button
                  type="button" variant="outline" size="sm" className="text-blue-700 hover:text-blue-800"
                  aria-label={`${receber ? "Receber" : "Pagar"} ${nomeConta(t)}`} onClick={() => onPagar(t)}
                >
                  {receber ? "Receber" : "Pagar"}
                </Button>
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );

  return (
    <Dialog open onOpenChange={(a) => !a && onFechar()}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>Nova conta {receber ? "a receber" : "a pagar"}</DialogTitle>
          <DialogDescription>
            {receber ? "Só para valores de fora das vendas. A venda a prazo já gera as parcelas sozinha." : "As notas de compra lançadas já geram as duplicatas sozinhas."}
          </DialogDescription>
        </DialogHeader>
        <div className="grid grid-cols-2 gap-3">
          {receber && campoPessoa}
          <div className="space-y-1 col-span-2">
            <Label htmlFor="desc-conta">Descrição</Label>
            <Input id="desc-conta" maxLength={200} placeholder={receber ? "" : "Aluguel, DAS do MEI, energia..."}
                   value={descricao} onChange={(e) => setDescricao(e.target.value)} />
          </div>
          {!receber && campoPessoa}
          <div className="space-y-1">
            <Label htmlFor="venc-conta">Vencimento</Label>
            <Input id="venc-conta" type="date" value={vencimento} onChange={(e) => setVencimento(e.target.value)} />
          </div>
          <div className="space-y-1">
            <Label htmlFor="valor-conta">Valor (R$)</Label>
            <Input id="valor-conta" inputMode="decimal" placeholder="0,00" value={valor} onChange={(e) => setValor(e.target.value)} />
          </div>
          <div className="space-y-1 col-span-2">
            <Label htmlFor="doc-conta">Documento (opcional)</Label>
            <Input id="doc-conta" maxLength={60} placeholder="Nº do boleto, da fatura..." value={documento}
                   onChange={(e) => setDocumento(e.target.value)} />
          </div>
        </div>
        <DialogFooter>
          <Button variant="outline" onClick={onFechar}>Voltar</Button>
          <Button className="bg-blue-700 hover:bg-blue-800" disabled={!valido || criar.isPending} onClick={() => criar.mutate()}>
            Lançar
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
