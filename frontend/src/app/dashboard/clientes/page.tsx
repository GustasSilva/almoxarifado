"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { FormProvider, useForm } from "react-hook-form";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarDocumento, formatarMoeda, numeroOuNulo } from "@/lib/formato";
import { Cliente, Page } from "@/types";
import { Situacao } from "@/components/situacao";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Campo } from "@/components/cadastro/campo";
import { EnderecoCampos, enderecoParaForm } from "@/components/cadastro/endereco-campos";
import { Plus, Pencil, Power } from "lucide-react";

type FormData = Omit<Cliente, "id" | "ativo">;

function paraForm(c?: Cliente): FormData {
  return {
    nome: c?.nome ?? "", cpfCnpj: c?.cpfCnpj ?? "", inscricaoEstadual: c?.inscricaoEstadual ?? "",
    indicadorIe: c?.indicadorIe ?? "NAO_CONTRIBUINTE", contato: c?.contato ?? "",
    telefone: c?.telefone ?? "", email: c?.email ?? "", prazoDias: c?.prazoDias ?? 0,
    limiteCredito: c?.limiteCredito ?? 0, endereco: enderecoParaForm(c?.endereco),
  };
}

export default function ClientesPage() {
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<Cliente | null>(null);
  const [page, setPage] = useState(0);
  const [busca, setBusca] = useState("");

  const { data, isLoading } = useQuery<Page<Cliente>>({
    queryKey: ["clientes", page, busca],
    queryFn: () => api.get("/api/clientes", { params: { page, size: 10, sort: "nome", busca } }).then((r) => r.data),
  });

  const form = useForm<FormData>({ defaultValues: paraForm() });
  const { register, handleSubmit, reset } = form;

  const save = useMutation({
    mutationFn: (d: FormData) =>
      editing ? api.put(`/api/clientes/${editing.id}`, d) : api.post("/api/clientes", d),
    onSuccess: () => {
      toast.success(editing ? "Cliente atualizado!" : "Cliente cadastrado!");
      qc.invalidateQueries({ queryKey: ["clientes"] });
      setOpen(false);
    },
    onError: (e) => toast.error(mensagemErro(e)),
  });

  const toggle = useMutation({
    mutationFn: (c: Cliente) =>
      c.ativo ? api.delete(`/api/clientes/${c.id}`) : api.patch(`/api/clientes/${c.id}/reativar`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["clientes"] });
      toast.success("Status atualizado!");
    },
    onError: (e) => toast.error(mensagemErro(e)),
  });

  function abrir(cliente: Cliente | null) {
    setEditing(cliente);
    reset(paraForm(cliente ?? undefined));
    setOpen(true);
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between gap-4">
        <Input
          className="max-w-sm bg-white"
          placeholder="Buscar por nome ou CPF/CNPJ"
          value={busca}
          onChange={(e) => { setBusca(e.target.value); setPage(0); }}
        />
        <Button onClick={() => abrir(null)} className="bg-blue-700 hover:bg-blue-800">
          <Plus size={16} className="mr-2" /> Novo cliente
        </Button>
      </div>

      <div className="rounded-lg bg-white">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Nome</TableHead>
              <TableHead>CPF/CNPJ</TableHead>
              <TableHead>Telefone</TableHead>
              <TableHead className="text-right">Prazo</TableHead>
              <TableHead className="text-right">Limite</TableHead>
              <TableHead>Status</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>
            )}
            {data?.content.length === 0 && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Nenhum cliente encontrado</TableCell></TableRow>
            )}
            {data?.content.map((c) => (
              <TableRow key={c.id}>
                <TableCell className="font-medium">{c.nome}</TableCell>
                <TableCell className="tabular-nums text-sm">{formatarDocumento(c.cpfCnpj)}</TableCell>
                <TableCell className="text-slate-500">{c.telefone ?? "-"}</TableCell>
                <TableCell className="text-right">{c.prazoDias ? `${c.prazoDias} dias` : "À vista"}</TableCell>
                <TableCell className="text-right">{formatarMoeda(c.limiteCredito)}</TableCell>
                <TableCell>
                  <Situacao tom={c.ativo ? "feito" : "neutro"}>{c.ativo ? "Ativo" : "Inativo"}</Situacao>
                </TableCell>
                <TableCell className="text-right">
                  <div className="flex gap-1 justify-end">
                    <Button size="icon" variant="ghost" aria-label="Editar" onClick={() => abrir(c)}><Pencil size={14} /></Button>
                    <Button size="icon" variant="ghost" aria-label={c.ativo ? "Desativar" : "Reativar"} onClick={() => toggle.mutate(c)}>
                      <Power size={14} className={c.ativo ? "text-slate-400 group-hover/button:text-red-700" : "text-blue-700"} />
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
            <DialogTitle>{editing ? "Editar cliente" : "Novo cliente"}</DialogTitle>
          </DialogHeader>
          <FormProvider {...form}>
            <form onSubmit={handleSubmit((d) => save.mutate(d))} className="space-y-4 mt-2">
              <div className="grid grid-cols-6 gap-4">
                <Campo label="Nome ou razão social" className="col-span-4"><Input required maxLength={150} {...register("nome")} /></Campo>
                <Campo label="CPF/CNPJ" className="col-span-2"><Input {...register("cpfCnpj")} /></Campo>
                <Campo label="ICMS" className="col-span-3">
                  <select {...register("indicadorIe")}>
                    <option value="NAO_CONTRIBUINTE">Não contribuinte</option>
                    <option value="CONTRIBUINTE">Contribuinte</option>
                    <option value="ISENTO">Isento de inscrição</option>
                  </select>
                </Campo>
                <Campo label="Inscrição estadual" className="col-span-3"><Input {...register("inscricaoEstadual")} /></Campo>
                <Campo label="Contato" className="col-span-2"><Input maxLength={100} {...register("contato")} /></Campo>
                <Campo label="Telefone" className="col-span-2"><Input maxLength={20} {...register("telefone")} /></Campo>
                <Campo label="E-mail" className="col-span-2"><Input type="email" {...register("email")} /></Campo>
                <Campo label="Prazo de pagamento (dias)" className="col-span-3">
                  <Input type="number" min={0} max={365} {...register("prazoDias", numeroOuNulo)} />
                </Campo>
                <Campo label="Limite de crédito (R$)" className="col-span-3">
                  <Input type="number" min={0} step="0.01" {...register("limiteCredito", numeroOuNulo)} />
                  <p className="text-xs text-slate-500">Zero: sem limite. Parcela vencida bloqueia a venda a prazo de qualquer jeito.</p>
                </Campo>
              </div>
              <EnderecoCampos />
              <div className="flex justify-end gap-2 pt-2">
                <Button type="button" variant="outline" onClick={() => setOpen(false)}>Cancelar</Button>
                <Button type="submit" className="bg-blue-700 hover:bg-blue-800" disabled={save.isPending}>
                  {save.isPending ? "Salvando..." : "Salvar"}
                </Button>
              </div>
            </form>
          </FormProvider>
        </DialogContent>
      </Dialog>
    </div>
  );
}
