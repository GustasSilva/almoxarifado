"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import api from "@/lib/api";
import { baixarArquivo } from "@/lib/baixar";
import { mensagemErro } from "@/lib/erro";
import {
  formatarChave, formatarData, formatarDataHora, formatarDocumento, formatarMoeda, formatarQuantidade, numeroOuNulo,
} from "@/lib/formato";
import { UNIDADES } from "@/lib/unidades";
import { NotaEntrada, NotaEntradaItem, Page, Produto } from "@/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Campo } from "@/components/cadastro/campo";
import { StatusNota } from "@/components/entrada/status-nota";
import { ArrowLeft, Download, PackageCheck, Plus, Trash2 } from "lucide-react";

type ProdutoBasico = { id: number; codigo: string; nome: string; unidadeMedida: string; unidadeCompra: string; fatorConversao: number };
type Escolha = { produtoId: number | null; fator: string };

interface NovoProduto {
  codigo: string;
  nome: string;
  unidadeMedida: string;
  unidadeCompra: string;
  fatorConversao: number;
  precoVenda: number | null;
  estoqueMinimo: number;
  ncm: string;
  cest: string;
  gtin: string;
  origem: number;
}

function rotulo(p: { codigo: string; nome: string }) {
  return `${p.codigo} — ${p.nome}`;
}

/** Caixa do fornecedor igual à unidade de compra do produto: usa o fator do cadastro. Mesma unidade de venda: 1. */
function fatorSugerido(item: NotaEntradaItem, p: ProdutoBasico, atual: string) {
  if (item.unidade === p.unidadeCompra) return String(p.fatorConversao);
  if (item.unidade === p.unidadeMedida) return "1";
  return atual;
}

function numero(texto: string) {
  const n = Number(texto.replace(",", "."));
  return Number.isFinite(n) ? n : 0;
}

export default function ConferenciaPage() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  const qc = useQueryClient();
  const [escolhas, setEscolhas] = useState<Record<number, Escolha>>({});
  const [textos, setTextos] = useState<Record<number, string>>({});
  const [itemNovo, setItemNovo] = useState<NotaEntradaItem | null>(null);

  const { data: nota, isLoading } = useQuery<NotaEntrada>({
    queryKey: ["nota-entrada", id],
    queryFn: () => api.get(`/api/notas-entrada/${id}`).then((r) => r.data),
  });

  const { data: produtos } = useQuery<Page<Produto>>({
    queryKey: ["produtos-todos"],
    queryFn: () => api.get("/api/produtos?size=2000&sort=nome").then((r) => r.data),
  });
  const ativos = useMemo(() => produtos?.content.filter((p) => p.ativo) ?? [], [produtos]);

  const pendente = nota?.status === "PENDENTE";

  // Sem escolha feita na tela, vale a sugestão da importação (de-para ou código de barras)
  function escolha(item: NotaEntradaItem): Escolha {
    return escolhas[item.id] ?? { produtoId: item.produto?.id ?? null, fator: String(item.fator ?? 1) };
  }
  function texto(item: NotaEntradaItem) {
    return textos[item.id] ?? (item.produto ? rotulo(item.produto) : "");
  }
  function produtoDe(item: NotaEntradaItem): ProdutoBasico | undefined {
    const produtoId = escolha(item).produtoId;
    return ativos.find((p) => p.id === produtoId) ?? (item.produto?.id === produtoId ? item.produto ?? undefined : undefined);
  }

  function escolherPorTexto(item: NotaEntradaItem, valor: string) {
    setTextos((t) => ({ ...t, [item.id]: valor }));
    const p = ativos.find((x) => rotulo(x) === valor);
    const atual = escolha(item);
    setEscolhas((e) => ({
      ...e,
      [item.id]: { produtoId: p?.id ?? null, fator: p ? fatorSugerido(item, p, atual.fator) : atual.fator },
    }));
  }

  function mudarFator(item: NotaEntradaItem, fator: string) {
    setEscolhas((e) => ({ ...e, [item.id]: { ...escolha(item), fator } }));
  }

  const semProduto = nota?.itens.filter((i) => !escolha(i).produtoId) ?? [];
  const semFator = nota?.itens.filter((i) => escolha(i).produtoId && numero(escolha(i).fator) <= 0) ?? [];
  const faltando = semProduto.length + semFator.length;

  const lancar = useMutation({
    mutationFn: () => api.post<NotaEntrada>(`/api/notas-entrada/${id}/lancar`, {
      itens: nota!.itens.map((i) => ({ itemId: i.id, produtoId: escolha(i).produtoId, fator: numero(escolha(i).fator) })),
    }),
    onSuccess: () => {
      toast.success("Entrada lançada no estoque!");
      for (const chave of ["nota-entrada", "notas-entrada", "produtos", "produtos-todos", "movimentacoes", "dashboard"]) {
        qc.invalidateQueries({ queryKey: [chave] });
      }
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao lançar a nota")),
  });

  const excluir = useMutation({
    mutationFn: () => api.delete(`/api/notas-entrada/${id}`),
    onSuccess: () => {
      toast.success("Importação excluída.");
      qc.invalidateQueries({ queryKey: ["notas-entrada"] });
      qc.invalidateQueries({ queryKey: ["compras-do-ano"] });
      router.push("/dashboard/entradas");
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao excluir")),
  });

  const { register, handleSubmit, reset } = useForm<NovoProduto>();

  function abrirNovo(item: NotaEntradaItem) {
    const unidadeConhecida = UNIDADES.includes(item.unidade) ? item.unidade : "UN";
    reset({
      codigo: item.gtin ?? item.codigoFornecedor,
      nome: item.descricao,
      unidadeMedida: "UN",
      unidadeCompra: unidadeConhecida,
      fatorConversao: 1,
      precoVenda: null,
      estoqueMinimo: 0,
      ncm: item.ncm ?? "",
      cest: item.cest ?? "",
      gtin: item.gtin ?? "",
      origem: item.origem ?? 0,
    });
    setItemNovo(item);
  }

  const criarProduto = useMutation({
    mutationFn: (d: NovoProduto) => api.post<Produto>("/api/produtos", {
      ...d, descricao: "", categoriaId: null, precoCusto: null, sujeitoSt: false, pesoKg: null,
    }),
    onSuccess: async ({ data: novo }) => {
      toast.success("Produto cadastrado!");
      const item = itemNovo!;
      setTextos((t) => ({ ...t, [item.id]: rotulo(novo) }));
      setEscolhas((e) => ({ ...e, [item.id]: { produtoId: novo.id, fator: fatorSugerido(item, novo, "1") } }));
      setItemNovo(null);
      await qc.invalidateQueries({ queryKey: ["produtos-todos"] });
      qc.invalidateQueries({ queryKey: ["produtos"] });
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao cadastrar produto")),
  });

  if (isLoading) return <p className="text-sm text-slate-400">Carregando...</p>;
  if (!nota) return <p className="text-sm text-slate-500">Nota não encontrada.</p>;

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between gap-4">
        <Link href="/dashboard/entradas" className="text-sm text-slate-500 hover:text-slate-800 inline-flex items-center gap-1">
          <ArrowLeft size={14} /> Notas de entrada
        </Link>
        <div className="flex gap-2">
          <Button variant="outline" onClick={() => baixarArquivo(`/api/notas-entrada/${nota.id}/xml`, `${nota.chave}-nfe.xml`)}>
            <Download size={16} className="mr-2" /> XML
          </Button>
          {pendente && (
            <Button variant="outline" onClick={() => excluir.mutate()} disabled={excluir.isPending}>
              <Trash2 size={16} className="mr-2 text-red-500" /> Excluir importação
            </Button>
          )}
        </div>
      </div>

      <div className="rounded-lg border bg-white shadow-xs p-5 grid gap-4 sm:grid-cols-4 text-sm">
        <div>
          <p className="text-slate-500">NF-e</p>
          <p className="font-medium">{nota.numero} <span className="text-slate-400">série {nota.serie}</span></p>
        </div>
        <div className="sm:col-span-2">
          <p className="text-slate-500">Fornecedor</p>
          <p className="font-medium">{nota.fornecedor.razaoSocial}</p>
          <p className="text-xs text-slate-400">{formatarDocumento(nota.fornecedor.cnpj)}</p>
        </div>
        <div>
          <p className="text-slate-500">Situação</p>
          <StatusNota status={nota.status} />
        </div>
        <div>
          <p className="text-slate-500">Emissão</p>
          <p className="font-medium">{formatarData(nota.dataEmissao)}</p>
        </div>
        <div>
          <p className="text-slate-500">Produtos</p>
          <p className="font-medium">{formatarMoeda(nota.valorProdutos)}</p>
        </div>
        <div>
          <p className="text-slate-500">Total da nota</p>
          <p className="font-medium">{formatarMoeda(nota.valorTotal)}</p>
        </div>
        <div>
          <p className="text-slate-500">Importada por</p>
          <p className="font-medium">{nota.importadaPor}</p>
        </div>
        <div className="sm:col-span-4">
          <p className="text-slate-500">Chave de acesso</p>
          <p className="font-mono text-xs">{formatarChave(nota.chave)}</p>
        </div>
        {nota.lancadaEm && (
          <p className="sm:col-span-4 text-emerald-700">
            Lançada no estoque por {nota.lancadaPor} em {formatarDataHora(nota.lancadaEm)}.
          </p>
        )}
      </div>

      {pendente && (
        <div className={`rounded-lg border p-4 text-sm space-y-2 ${faltando > 0 ? "border-amber-300 bg-amber-50 text-amber-900" : "border-blue-200 bg-blue-50 text-blue-900"}`}>
          <p className="font-medium">Esta nota ainda não entrou no estoque.</p>
          {semProduto.length > 0 && (
            <div>
              <p>Falta ligar a um produto da loja:</p>
              <ul className="list-disc pl-5">
                {semProduto.map((i) => (
                  <li key={i.id}>
                    <button type="button" className="text-left underline underline-offset-2 hover:no-underline"
                            onClick={() => document.getElementById(`produto-item-${i.numero}`)?.focus()}>
                      {i.descricao}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          )}
          {semFator.length > 0 && (
            <p>Falta o fator {semFator.length === 1 ? "do item" : "dos itens"} {semFator.map((i) => i.numero).join(", ")}.</p>
          )}
          <p>
            {semProduto.length > 0
              ? "Escolha o produto na lista; se a loja ainda não tem, cadastre. "
              : "Confira os itens e clique em Lançar no estoque, no fim da página. "}
            O fator é quantas unidades da loja vêm em uma do fornecedor: caixa com 100 tem fator 100.
          </p>
          {Object.keys(escolhas).length > 0 && <p>O que você ligou aqui só fica guardado depois de lançar.</p>}
        </div>
      )}

      <datalist id="lista-produtos">
        {ativos.map((p) => <option key={p.id} value={rotulo(p)} />)}
      </datalist>

      <div className="rounded-lg border bg-white shadow-xs overflow-x-auto">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>#</TableHead>
              <TableHead>Item do fornecedor</TableHead>
              <TableHead className="text-right">Qtd</TableHead>
              <TableHead className="text-right">Custo</TableHead>
              <TableHead className="min-w-64">Produto da loja</TableHead>
              <TableHead>Fator</TableHead>
              <TableHead className="text-right">Entra no estoque</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {nota.itens.map((item) => {
              const e = escolha(item);
              const p = produtoDe(item);
              const fator = numero(e.fator);
              const qtdEstoque = item.quantidade * fator;
              return (
                <TableRow key={item.id} data-item={item.numero} className={pendente && !e.produtoId ? "bg-amber-50/60 hover:bg-amber-50" : ""}>
                  <TableCell className="text-slate-400">{item.numero}</TableCell>
                  <TableCell className="max-w-72 whitespace-normal">
                    <p className="font-medium text-sm">{item.descricao}</p>
                    <p className="text-xs text-slate-400">
                      cód. {item.codigoFornecedor}{item.ncm && ` · NCM ${item.ncm}`}{item.gtin && ` · ${item.gtin}`}
                    </p>
                  </TableCell>
                  <TableCell className="text-right whitespace-nowrap">
                    {formatarQuantidade(item.quantidade)} {item.unidade}
                  </TableCell>
                  <TableCell className="text-right">{formatarMoeda(item.custoTotal)}</TableCell>
                  <TableCell className="whitespace-normal">
                    {pendente && (
                      <div className="flex gap-1">
                        <Input
                          id={`produto-item-${item.numero}`}
                          list="lista-produtos"
                          aria-label={`Produto do item ${item.numero}`}
                          placeholder="Digite código ou nome..."
                          value={texto(item)}
                          title={texto(item)}
                          onChange={(ev) => escolherPorTexto(item, ev.target.value)}
                          className={e.produtoId ? "" : "border-amber-400"}
                        />
                        <Button type="button" size="lg" variant="outline" title="Cadastrar produto com os dados do item"
                                aria-label={`Novo produto para o item ${item.numero}`} onClick={() => abrirNovo(item)}>
                          <Plus size={14} />{!e.produtoId && "Novo produto"}
                        </Button>
                      </div>
                    )}
                    {pendente && !e.produtoId && texto(item).trim() !== "" && (
                      <p className="mt-1 text-xs text-amber-800">Ainda não ligado: escolha uma opção da lista.</p>
                    )}
                    {!pendente && (
                      <span className="text-sm">{item.produto ? rotulo(item.produto) : "-"}</span>
                    )}
                  </TableCell>
                  <TableCell>
                    {pendente ? (
                      <Input
                        type="number" min={0.0001} step="0.0001" className="w-24"
                        aria-label={`Fator do item ${item.numero}`}
                        value={e.fator}
                        onChange={(ev) => mudarFator(item, ev.target.value)}
                      />
                    ) : (
                      formatarQuantidade(item.fator)
                    )}
                  </TableCell>
                  <TableCell className="text-right whitespace-nowrap">
                    {qtdEstoque > 0 ? (
                      <>
                        <p className="font-medium">{formatarQuantidade(qtdEstoque)} {p?.unidadeMedida ?? ""}</p>
                        <p className="text-xs text-slate-500">
                          {formatarMoeda(Math.round((item.custoTotal / qtdEstoque) * 10000) / 10000)} cada
                        </p>
                      </>
                    ) : "-"}
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      </div>

      {pendente && (
        <div className="flex items-center justify-end gap-4">
          {faltando > 0 && (
            <p className="text-sm text-amber-800">
              {faltando === 1 ? "Falta completar 1 item" : `Falta completar ${faltando} itens`} de {nota.itens.length} para poder lançar.
            </p>
          )}
          <Button onClick={() => lancar.mutate()} disabled={faltando > 0 || lancar.isPending} className="bg-blue-700 hover:bg-blue-800">
            <PackageCheck size={16} className="mr-2" /> {lancar.isPending ? "Lançando..." : "Lançar no estoque"}
          </Button>
        </div>
      )}

      <Dialog open={itemNovo != null} onOpenChange={(aberto) => !aberto && setItemNovo(null)}>
        <DialogContent className="sm:max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>Novo produto</DialogTitle>
          </DialogHeader>
          <p className="text-sm text-slate-500">Dados trazidos do item {itemNovo?.numero} da nota. Confira antes de salvar.</p>
          <form onSubmit={handleSubmit((d) => criarProduto.mutate(d))} className="space-y-4">
            <div className="grid grid-cols-6 gap-4">
              <Campo label="Código" className="col-span-2"><Input required maxLength={50} {...register("codigo")} /></Campo>
              <Campo label="Nome" className="col-span-4"><Input required maxLength={150} {...register("nome")} /></Campo>
              <Campo label="Unidade de venda" className="col-span-2">
                <select {...register("unidadeMedida")}>{UNIDADES.map((u) => <option key={u}>{u}</option>)}</select>
              </Campo>
              <Campo label="Unidade de compra" className="col-span-2">
                <select {...register("unidadeCompra")}>{UNIDADES.map((u) => <option key={u}>{u}</option>)}</select>
              </Campo>
              <Campo label="Unidades por compra" className="col-span-2">
                <Input type="number" required min={0.0001} step="0.0001" {...register("fatorConversao", numeroOuNulo)} />
              </Campo>
              <Campo label="Preço de venda (R$)" className="col-span-2">
                <Input type="number" min={0} step="0.0001" {...register("precoVenda", numeroOuNulo)} />
              </Campo>
              <Campo label="Estoque mínimo" className="col-span-2">
                <Input type="number" required min={0} step="0.001" {...register("estoqueMinimo", numeroOuNulo)} />
              </Campo>
              <Campo label="Origem" className="col-span-2">
                <Input type="number" required min={0} max={8} {...register("origem", numeroOuNulo)} />
              </Campo>
              <Campo label="NCM" className="col-span-2"><Input {...register("ncm")} /></Campo>
              <Campo label="CEST" className="col-span-2"><Input {...register("cest")} /></Campo>
              <Campo label="Código de barras" className="col-span-2"><Input {...register("gtin")} /></Campo>
            </div>
            <p className="text-xs text-slate-500">
              O código de barras do XML é o da unidade do fornecedor ({itemNovo?.unidade}). Se o produto for vendido
              em outra unidade, apague ou troque.
            </p>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setItemNovo(null)}>Cancelar</Button>
              <Button type="submit" className="bg-blue-700 hover:bg-blue-800" disabled={criarProduto.isPending}>
                {criarProduto.isPending ? "Salvando..." : "Salvar produto"}
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
