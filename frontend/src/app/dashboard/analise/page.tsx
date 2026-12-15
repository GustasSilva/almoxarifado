"use client";

import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarData, formatarMoeda, formatarQuantidade } from "@/lib/formato";
import { AnaliseProdutos, ClasseAbc, ItemAnalise } from "@/types";
import { formatarPercentual } from "@/components/mei/medidor";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { ArrowDown, Info } from "lucide-react";

const PERIODOS = [
  { valor: "30", nome: "Últimos 30 dias" },
  { valor: "90", nome: "Últimos 90 dias" },
  { valor: "180", nome: "Últimos 6 meses" },
  { valor: "365", nome: "Último ano" },
  { valor: "datas", nome: "Escolher datas" },
];

const EXPLICACAO: Record<ClasseAbc, string> = {
  A: "maior receita, até passar de 80%",
  B: "os seguintes, até 95%",
  C: "o restante",
};

type Ordem = "receita" | "margem" | "margemPercentual" | "giro";
const LINHAS = 50;
/** Com menos tempo de venda que isso, a curva e o giro ainda mudam muito de uma semana para outra. */
const DIAS_PARA_CONFIAR = 90;

/** Data local em aaaa-mm-dd, sem passar pelo fuso UTC. */
function dia(data: Date) {
  return `${data.getFullYear()}-${String(data.getMonth() + 1).padStart(2, "0")}-${String(data.getDate()).padStart(2, "0")}`;
}

function diasAtras(dias: number) {
  const data = new Date();
  data.setDate(data.getDate() - dias);
  return dia(data);
}

export default function AnalisePage() {
  const [periodo, setPeriodo] = useState("90");
  const [de, setDe] = useState(() => diasAtras(89));
  const [ate, setAte] = useState(() => dia(new Date()));
  const datas = periodo === "datas" ? { inicio: de, fim: ate } : { inicio: diasAtras(Number(periodo) - 1), fim: dia(new Date()) };

  const { data, isLoading, error } = useQuery<AnaliseProdutos>({
    queryKey: ["gestao", "produtos", datas.inicio, datas.fim],
    queryFn: () => api.get("/api/gestao/produtos", { params: datas }).then((r) => r.data),
    enabled: !!datas.inicio && !!datas.fim && datas.inicio <= datas.fim,
    placeholderData: (anterior) => anterior,
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end gap-3">
        <div className="space-y-1">
          <label htmlFor="periodo" className="text-sm font-medium">Período</label>
          <select
            id="periodo" className="block h-9 rounded-md border bg-white px-3 text-sm"
            value={periodo} onChange={(e) => setPeriodo(e.target.value)}
          >
            {PERIODOS.map((p) => <option key={p.valor} value={p.valor}>{p.nome}</option>)}
          </select>
        </div>
        {periodo === "datas" && (
          <>
            <div className="space-y-1">
              <label htmlFor="de" className="text-sm font-medium">De</label>
              <Input id="de" type="date" className="h-9 bg-white" max={ate} value={de} onChange={(e) => setDe(e.target.value)} />
            </div>
            <div className="space-y-1">
              <label htmlFor="ate" className="text-sm font-medium">Até</label>
              <Input id="ate" type="date" className="h-9 bg-white" min={de} max={dia(new Date())} value={ate} onChange={(e) => setAte(e.target.value)} />
            </div>
          </>
        )}
      </div>

      {error ? (
        <p className="rounded-lg border bg-white p-6 text-sm text-slate-600 shadow-xs">
          {mensagemErro(error, "Não foi possível montar a análise.")}
        </p>
      ) : isLoading || !data ? <Skeleton className="h-96" /> : <Analise dados={data} />}
    </div>
  );
}

function Analise({ dados }: { dados: AnaliseProdutos }) {
  return (
    <>
      <AvisoHistorico primeiraVenda={dados.primeiraVenda} />

      <dl className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <Numero rotulo="Receita" valor={formatarMoeda(dados.receita)} nota="Vendas menos devoluções, já com os descontos." />
        <Numero rotulo="Margem bruta" valor={formatarMoeda(dados.margem)} nota="Receita menos o custo da mercadoria no dia da venda." />
        <Numero
          rotulo="Margem sobre a receita" valor={formatarPercentual(dados.margemPercentual)}
          nota={dados.receitaSemCusto > 0
            ? `Fora ${formatarMoeda(dados.receitaSemCusto)} de produtos sem custo cadastrado.`
            : "Antes de aluguel, taxa do cartão e imposto."}
        />
        <Numero
          rotulo="Estoque sem venda" valor={formatarMoeda(dados.valorParado)}
          nota={`${dados.parados.length} ${dados.parados.length === 1 ? "produto parado" : "produtos parados"} no período, a preço de custo.`}
        />
      </dl>

      <CurvaAbc dados={dados} />
      <Parados dados={dados} />
    </>
  );
}

function AvisoHistorico({ primeiraVenda }: { primeiraVenda?: string | null }) {
  const dias = primeiraVenda
    ? Math.round((Date.parse(dia(new Date())) - Date.parse(primeiraVenda)) / 86_400_000) + 1
    : 0;
  if (dias >= DIAS_PARA_CONFIAR) return null;
  return (
    <p className="flex items-start gap-2 rounded-md border border-blue-200 bg-blue-50 px-3 py-2 text-sm text-blue-900">
      <Info size={16} className="mt-0.5 shrink-0" aria-hidden />
      {primeiraVenda
        ? `A loja tem ${dias} ${dias === 1 ? "dia" : "dias"} de venda no sistema. Com menos de 3 meses, a curva ABC e o giro ainda mudam muito: use como primeira pista.`
        : "Ainda não há vendas. A curva ABC, a margem e o giro aparecem a partir da primeira venda faturada."}
    </p>
  );
}

function CurvaAbc({ dados }: { dados: AnaliseProdutos }) {
  const [classe, setClasse] = useState<ClasseAbc | null>(null);
  const [busca, setBusca] = useState("");
  const [ordem, setOrdem] = useState<Ordem>("receita");
  const [todas, setTodas] = useState(false);

  const termo = busca.trim().toLowerCase();
  const filtrados = dados.produtos
    .filter((p) => (!classe || p.classe === classe)
      && (!termo || p.nome.toLowerCase().includes(termo) || p.codigo.toLowerCase().includes(termo)))
    // Sem valor (custo não cadastrado) fica no fim, em qualquer ordem
    .sort((a, b) => (b[ordem] ?? -Infinity) - (a[ordem] ?? -Infinity) || b.receita - a.receita);
  const visiveis = todas ? filtrados : filtrados.slice(0, LINHAS);

  const coluna = (chave: Ordem, nome: string) => (
    <TableHead className="text-right" aria-sort={ordem === chave ? "descending" : undefined}>
      <button
        type="button" onClick={() => setOrdem(chave)}
        className={`inline-flex items-center gap-1 hover:text-slate-900 ${ordem === chave ? "text-slate-900" : ""}`}
      >
        {ordem === chave && <ArrowDown size={12} aria-hidden />}{nome}
      </button>
    </TableHead>
  );

  return (
    <section className="space-y-4 rounded-lg border bg-white p-5 shadow-xs" aria-labelledby="titulo-abc">
      <h3 id="titulo-abc" className="text-xs font-medium uppercase tracking-wide text-slate-500">Curva ABC por receita</h3>

      <ul className="space-y-1">
        {dados.classes.map((c) => (
          <li key={c.classe}>
            <button
              type="button" aria-pressed={classe === c.classe} disabled={c.produtos === 0}
              onClick={() => setClasse(classe === c.classe ? null : c.classe)}
              className={`grid w-full grid-cols-[2rem_1fr_4rem] items-center gap-x-3 gap-y-1 rounded-md px-2 py-2 text-left text-sm sm:grid-cols-[2rem_21rem_1fr_4rem] ${
                classe === c.classe ? "bg-slate-100" : "enabled:hover:bg-slate-50"} disabled:opacity-60`}
            >
              <span className="text-lg font-semibold text-slate-900">{c.classe}</span>
              <span className="text-slate-600">
                <strong className="font-medium text-slate-900">{c.produtos} {c.produtos === 1 ? "produto" : "produtos"}</strong>
                {" "}· {EXPLICACAO[c.classe]}
              </span>
              <span className="order-last col-span-3 h-2 rounded-full sm:order-none sm:col-span-1" style={{ backgroundColor: "#cce3fd" }} aria-hidden>
                <span className="block h-2 rounded-full" style={{ width: `${Math.max(0, Math.min(100, c.participacao))}%`, backgroundColor: "#257de0" }} />
              </span>
              <span className="text-right font-mono tabular-nums text-slate-900">{formatarPercentual(c.participacao)}</span>
            </button>
          </li>
        ))}
      </ul>

      <div className="flex flex-wrap items-center gap-3 border-t pt-4">
        <Input
          aria-label="Buscar produto" placeholder="Buscar por nome ou código" className="h-9 w-72"
          value={busca} onChange={(e) => setBusca(e.target.value)}
        />
        {classe && (
          <Button variant="outline" size="sm" onClick={() => setClasse(null)}>Só a classe {classe}: mostrar todas</Button>
        )}
      </div>

      <div className="rounded-md border">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Classe</TableHead>
              <TableHead>Produto</TableHead>
              <TableHead className="text-right">Vendido</TableHead>
              {coluna("receita", "Receita")}
              <TableHead className="text-right">Acumulado</TableHead>
              {coluna("margem", "Margem")}
              {coluna("margemPercentual", "Margem %")}
              {coluna("giro", "Giro")}
              <TableHead className="text-right">Estoque dura</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {visiveis.length === 0 && (
              <TableRow>
                <TableCell colSpan={9} className="py-8 text-center text-slate-500">
                  {dados.produtos.length === 0 ? "Nenhuma venda no período." : "Nenhum produto encontrado."}
                </TableCell>
              </TableRow>
            )}
            {visiveis.map((p) => <Linha key={p.produtoId} item={p} />)}
          </TableBody>
        </Table>
      </div>
      {filtrados.length > visiveis.length && (
        <Button variant="outline" size="sm" onClick={() => setTodas(true)}>Mostrar os {filtrados.length} produtos</Button>
      )}

      <p className="text-xs text-slate-500">
        Giro: quantas vezes o estoque médio foi vendido no período. Estoque dura: dias que o disponível de hoje
        aguenta no ritmo do período.
      </p>
    </section>
  );
}

function Linha({ item }: { item: ItemAnalise }) {
  return (
    <TableRow>
      <TableCell className="font-semibold">{item.classe}</TableCell>
      <TableCell className="max-w-80 whitespace-normal">
        <span className="font-medium text-slate-800">{item.nome}</span>
        <span className="block text-xs text-slate-500">{item.codigo}{item.categoria && ` · ${item.categoria}`}</span>
      </TableCell>
      <TableCell className="text-right font-mono tabular-nums">{formatarQuantidade(item.quantidade)} {item.unidade}</TableCell>
      <TableCell className="text-right font-mono tabular-nums">{formatarMoeda(item.receita)}</TableCell>
      <TableCell className="text-right font-mono tabular-nums text-slate-500">{formatarPercentual(item.acumulado)}</TableCell>
      {item.margem == null ? (
        <TableCell colSpan={2} className="text-right text-xs text-slate-500">vendido sem custo cadastrado</TableCell>
      ) : (
        <>
          <TableCell className="text-right font-mono tabular-nums">{formatarMoeda(item.margem)}</TableCell>
          <TableCell className="text-right font-mono tabular-nums">
            {formatarPercentual(item.margemPercentual)}
            {item.margem < 0 && item.receita > 0 && <span className="block font-sans text-xs text-red-700">prejuízo</span>}
          </TableCell>
        </>
      )}
      <TableCell className="text-right font-mono tabular-nums">
        {item.giro == null ? "—" : item.giro.toLocaleString("pt-BR", { minimumFractionDigits: 1 })}
      </TableCell>
      <TableCell className="text-right tabular-nums">
        {item.disponivel <= 0 ? "acabou"
          : item.coberturaDias == null ? "—"
          : item.coberturaDias > 365 ? "mais de 1 ano"
          : `${item.coberturaDias} ${item.coberturaDias === 1 ? "dia" : "dias"}`}
      </TableCell>
    </TableRow>
  );
}

function Parados({ dados }: { dados: AnaliseProdutos }) {
  const [todos, setTodos] = useState(false);
  const visiveis = todos ? dados.parados : dados.parados.slice(0, 10);
  return (
    <section className="space-y-3 rounded-lg border bg-white p-5 shadow-xs" aria-labelledby="titulo-parados">
      <div>
        <h3 id="titulo-parados" className="text-xs font-medium uppercase tracking-wide text-slate-500">Parados no estoque</h3>
        <p className="mt-1 text-sm text-slate-600">Têm estoque e não venderam no período, do maior valor para o menor.</p>
      </div>
      <div className="rounded-md border">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Produto</TableHead>
              <TableHead className="text-right">Estoque</TableHead>
              <TableHead className="text-right">Valor a custo</TableHead>
              <TableHead>Última venda</TableHead>
              <TableHead>Última compra</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {visiveis.length === 0 && (
              <TableRow><TableCell colSpan={5} className="py-8 text-center text-slate-500">Nenhum produto parado.</TableCell></TableRow>
            )}
            {visiveis.map((p) => (
              <TableRow key={p.produtoId}>
                <TableCell className="max-w-80 whitespace-normal">
                  <span className="font-medium text-slate-800">{p.nome}</span>
                  <span className="block text-xs text-slate-500">{p.codigo}</span>
                </TableCell>
                <TableCell className="text-right font-mono tabular-nums">{formatarQuantidade(p.estoque)} {p.unidade}</TableCell>
                <TableCell className="text-right font-mono tabular-nums">{p.valorEstoque == null ? "sem custo" : formatarMoeda(p.valorEstoque)}</TableCell>
                <TableCell>{p.ultimaVenda ? formatarData(p.ultimaVenda) : "nunca vendeu"}</TableCell>
                <TableCell>{formatarData(p.ultimaCompra)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>
      {dados.parados.length > visiveis.length && (
        <Button variant="outline" size="sm" onClick={() => setTodos(true)}>Mostrar os {dados.parados.length} produtos parados</Button>
      )}
    </section>
  );
}

function Numero({ rotulo, valor, nota }: { rotulo: string; valor: string; nota?: string }) {
  return (
    <div className="rounded-lg border bg-white p-4 shadow-xs">
      <dt className="text-xs text-slate-500">{rotulo}</dt>
      <dd className="mt-0.5 text-2xl font-semibold text-slate-800">{valor}</dd>
      {nota && <dd className="mt-1 text-xs text-slate-500">{nota}</dd>}
    </div>
  );
}
