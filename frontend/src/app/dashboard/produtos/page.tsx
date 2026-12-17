"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarMoeda, formatarQuantidade, numeroOuNulo } from "@/lib/formato";
import { UNIDADES } from "@/lib/unidades";
import { Produto, Categoria, Page } from "@/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Situacao } from "@/components/situacao";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Campo } from "@/components/cadastro/campo";
import { Plus, Pencil, Power } from "lucide-react";

type FormData = Omit<Produto, "id" | "categoriaNome" | "estoqueAtual" | "estoqueReservado" | "estoqueDisponivel" | "ativo">;

/** Tabela de origem da mercadoria da NF-e; a posição é o código. */
const ORIGENS = [
  "Nacional",
  "Estrangeira, importação direta",
  "Estrangeira, comprada no mercado interno",
  "Nacional, importação entre 40% e 70%",
  "Nacional, processo produtivo básico",
  "Nacional, importação até 40%",
  "Estrangeira, importação direta, sem similar",
  "Estrangeira, mercado interno, sem similar",
  "Nacional, importação acima de 70%",
];

function paraForm(p?: Produto): FormData {
  return {
    codigo: p?.codigo ?? "", nome: p?.nome ?? "", descricao: p?.descricao ?? "",
    categoriaId: p?.categoriaId ?? null, unidadeMedida: p?.unidadeMedida ?? "UN",
    unidadeCompra: p?.unidadeCompra ?? "UN", fatorConversao: p?.fatorConversao ?? 1,
    estoqueMinimo: p?.estoqueMinimo ?? 0, precoCusto: p?.precoCusto ?? null, precoVenda: p?.precoVenda ?? null,
    ncm: p?.ncm ?? "", cest: p?.cest ?? "", origem: p?.origem ?? 0, gtin: p?.gtin ?? "",
    sujeitoSt: p?.sujeitoSt ?? false, pesoKg: p?.pesoKg ?? null,
  };
}

export default function ProdutosPage() {
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<Produto | null>(null);
  const [page, setPage] = useState(0);

  const { data, isLoading } = useQuery<Page<Produto>>({
    queryKey: ["produtos", page],
    queryFn: () => api.get(`/api/produtos?page=${page}&size=10&sort=nome`).then((r) => r.data),
  });

  const { data: categorias = [] } = useQuery<Categoria[]>({
    queryKey: ["categorias"],
    queryFn: () => api.get("/api/categorias").then((r) => r.data),
  });

  const { register, handleSubmit, reset } = useForm<FormData>({ defaultValues: paraForm() });

  const save = useMutation({
    mutationFn: (d: FormData) =>
      editing
        ? api.put(`/api/produtos/${editing.id}`, d)
        : api.post("/api/produtos", d),
    onSuccess: () => {
      toast.success(editing ? "Produto atualizado!" : "Produto cadastrado!");
      qc.invalidateQueries({ queryKey: ["produtos"] });
      setOpen(false);
    },
    onError: (e) => toast.error(mensagemErro(e, "Erro ao salvar produto")),
  });

  const toggle = useMutation({
    mutationFn: (p: Produto) =>
      p.ativo
        ? api.delete(`/api/produtos/${p.id}`)
        : api.patch(`/api/produtos/${p.id}/reativar`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["produtos"] });
      toast.success("Status atualizado!");
    },
    onError: (e) => toast.error(mensagemErro(e)),
  });

  function abrir(produto: Produto | null) {
    setEditing(produto);
    reset(paraForm(produto ?? undefined));
    setOpen(true);
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <p className="text-sm text-slate-500">Catálogo de produtos do almoxarifado</p>
        <Button onClick={() => abrir(null)} className="bg-blue-700 hover:bg-blue-800">
          <Plus size={16} className="mr-2" /> Novo produto
        </Button>
      </div>

      <div className="rounded-lg bg-white">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Código</TableHead>
              <TableHead>Nome</TableHead>
              <TableHead>Categoria</TableHead>
              <TableHead>UN</TableHead>
              <TableHead className="text-right" title="Físico; com reserva, mostra também o reservado e o disponível">Estoque</TableHead>
              <TableHead className="text-right">Mínimo</TableHead>
              <TableHead className="text-right">Custo</TableHead>
              <TableHead className="text-right">Venda</TableHead>
              <TableHead>NCM</TableHead>
              <TableHead>Status</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && (
              <TableRow><TableCell colSpan={11} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>
            )}
            {data?.content.map((p) => (
              <TableRow key={p.id}>
                <TableCell className="tabular-nums text-sm">{p.codigo}</TableCell>
                <TableCell className="font-medium">{p.nome}</TableCell>
                <TableCell className="text-sm text-slate-500">{p.categoriaNome ?? <span className="text-slate-300">—</span>}</TableCell>
                <TableCell>{p.unidadeMedida}</TableCell>
                <TableCell className={`text-right font-medium ${p.estoqueAtual < p.estoqueMinimo ? "text-red-700" : ""}`}>
                  {formatarQuantidade(p.estoqueAtual)}
                  {p.estoqueReservado > 0 && (
                    <div className="text-xs font-normal text-amber-700 whitespace-nowrap" title="Reservado para pedidos confirmados">
                      {formatarQuantidade(p.estoqueReservado)} reserv. · {formatarQuantidade(p.estoqueDisponivel)} disp.
                    </div>
                  )}
                </TableCell>
                <TableCell className="text-right text-slate-500">{p.estoqueMinimo}</TableCell>
                <TableCell className="text-right">
                  {formatarMoeda(p.precoCusto)}
                </TableCell>
                <TableCell className="text-right">{formatarMoeda(p.precoVenda)}</TableCell>
                <TableCell className="tabular-nums text-sm">{p.ncm ?? <span className="text-amber-600">falta</span>}</TableCell>
                <TableCell>
                  <Situacao tom={p.ativo ? "feito" : "neutro"}>{p.ativo ? "Ativo" : "Inativo"}</Situacao>
                </TableCell>
                <TableCell className="text-right">
                  <div className="flex gap-1 justify-end">
                    <Button size="icon" variant="ghost" aria-label="Editar" onClick={() => abrir(p)}><Pencil size={14} /></Button>
                    <Button size="icon" variant="ghost" aria-label={p.ativo ? "Desativar" : "Reativar"} onClick={() => toggle.mutate(p)}>
                      <Power size={14} className={p.ativo ? "text-slate-400 group-hover/button:text-red-700" : "text-blue-700"} />
                    </Button>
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

      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent className="sm:max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>{editing ? "Editar produto" : "Novo produto"}</DialogTitle>
          </DialogHeader>
          <form onSubmit={handleSubmit((d) => save.mutate(d))} className="space-y-4 mt-2">
            <div className="grid grid-cols-6 gap-4">
              <Campo label="Código" className="col-span-2"><Input required maxLength={50} {...register("codigo")} /></Campo>
              <Campo label="Nome" className="col-span-4"><Input required maxLength={150} {...register("nome")} /></Campo>
              <Campo label="Categoria" className="col-span-2">
                <select {...register("categoriaId", numeroOuNulo)}>
                  <option value="">Sem categoria</option>
                  {categorias.map((c) => (
                    <option key={c.id} value={c.id}>{c.nome}</option>
                  ))}
                </select>
              </Campo>
              <Campo label="Descrição" className="col-span-4"><Input maxLength={500} {...register("descricao")} /></Campo>
              <Campo label="Unidade de venda" className="col-span-2">
                <select {...register("unidadeMedida")}>{UNIDADES.map((u) => <option key={u}>{u}</option>)}</select>
              </Campo>
              <Campo label="Unidade de compra" className="col-span-2">
                <select {...register("unidadeCompra")}>{UNIDADES.map((u) => <option key={u}>{u}</option>)}</select>
              </Campo>
              <Campo label="Unidades por compra" className="col-span-2">
                <Input type="number" min={0.0001} step="0.0001" title="Quantas unidades de venda vêm em uma de compra. Ex.: caixa com 100 = 100" {...register("fatorConversao", numeroOuNulo)} />
              </Campo>
              <Campo label="Custo unitário (R$)" className="col-span-2">
                <Input type="number" min={0} step="0.0001" {...register("precoCusto", numeroOuNulo)} />
              </Campo>
              <Campo label="Preço de venda (R$)" className="col-span-2">
                <Input type="number" min={0} step="0.0001" {...register("precoVenda", numeroOuNulo)} />
              </Campo>
              <Campo label="Estoque mínimo" className="col-span-2">
                <Input type="number" required min={0} step="0.001" {...register("estoqueMinimo", numeroOuNulo)} />
              </Campo>
              <Campo label="NCM" className="col-span-2"><Input placeholder="0000.00.00" {...register("ncm")} /></Campo>
              <Campo label="CEST" className="col-span-2"><Input placeholder="00.000.00" {...register("cest")} /></Campo>
              <Campo label="Código de barras" className="col-span-2"><Input {...register("gtin")} /></Campo>
              <Campo label="Origem" className="col-span-4">
                <select {...register("origem", numeroOuNulo)}>
                  {ORIGENS.map((o, i) => <option key={i} value={i}>{i} - {o}</option>)}
                </select>
              </Campo>
              <Campo label="Peso (kg)" className="col-span-2">
                <Input type="number" min={0} step="0.0001" {...register("pesoKg", numeroOuNulo)} />
              </Campo>
              <label className="col-span-6 flex items-center gap-2 text-sm">
                <input type="checkbox" {...register("sujeitoSt")} />
                Produto com substituição tributária (ST)
              </label>
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <Button type="button" variant="outline" onClick={() => setOpen(false)}>Cancelar</Button>
              <Button type="submit" className="bg-blue-700 hover:bg-blue-800" disabled={save.isPending}>
                {save.isPending ? "Salvando..." : "Salvar"}
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
