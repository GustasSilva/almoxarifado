"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { FormProvider, useForm } from "react-hook-form";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarDocumento } from "@/lib/formato";
import { Fornecedor } from "@/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Campo } from "@/components/cadastro/campo";
import { EnderecoCampos, enderecoParaForm } from "@/components/cadastro/endereco-campos";
import { Plus, Pencil } from "lucide-react";

type FormData = Omit<Fornecedor, "id">;

function paraForm(f?: Fornecedor): FormData {
  return {
    razaoSocial: f?.razaoSocial ?? "", cnpj: f?.cnpj ?? "", inscricaoEstadual: f?.inscricaoEstadual ?? "",
    contato: f?.contato ?? "", email: f?.email ?? "", telefone: f?.telefone ?? "",
    endereco: enderecoParaForm(f?.endereco),
  };
}

export default function FornecedoresPage() {
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<Fornecedor | null>(null);

  const { data = [], isLoading } = useQuery<Fornecedor[]>({
    queryKey: ["fornecedores"],
    queryFn: () => api.get("/api/fornecedores").then((r) => r.data),
  });

  const form = useForm<FormData>({ defaultValues: paraForm() });
  const { register, handleSubmit, reset } = form;

  const save = useMutation({
    mutationFn: (d: FormData) =>
      editing ? api.put(`/api/fornecedores/${editing.id}`, d) : api.post("/api/fornecedores", d),
    onSuccess: () => {
      toast.success(editing ? "Fornecedor atualizado!" : "Fornecedor cadastrado!");
      qc.invalidateQueries({ queryKey: ["fornecedores"] });
      setOpen(false);
    },
    onError: (e) => toast.error(mensagemErro(e)),
  });

  function abrir(fornecedor: Fornecedor | null) {
    setEditing(fornecedor);
    reset(paraForm(fornecedor ?? undefined));
    setOpen(true);
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <p className="text-sm text-slate-500">Cadastro de fornecedores</p>
        <Button onClick={() => abrir(null)} className="bg-blue-700 hover:bg-blue-800">
          <Plus size={16} className="mr-2" /> Novo fornecedor
        </Button>
      </div>

      <div className="rounded-lg border bg-white shadow-sm">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Razão Social</TableHead>
              <TableHead>CNPJ</TableHead>
              <TableHead>E-mail</TableHead>
              <TableHead>Telefone</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && (
              <TableRow><TableCell colSpan={5} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>
            )}
            {data.map((f) => (
              <TableRow key={f.id}>
                <TableCell className="font-medium">{f.razaoSocial}</TableCell>
                <TableCell className="font-mono text-sm">{formatarDocumento(f.cnpj)}</TableCell>
                <TableCell className="text-slate-500">{f.email ?? "-"}</TableCell>
                <TableCell className="text-slate-500">{f.telefone ?? "-"}</TableCell>
                <TableCell className="text-right">
                  <Button size="icon" variant="ghost" aria-label="Editar" onClick={() => abrir(f)}><Pencil size={14} /></Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>

      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent className="sm:max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>{editing ? "Editar fornecedor" : "Novo fornecedor"}</DialogTitle>
          </DialogHeader>
          <FormProvider {...form}>
            <form onSubmit={handleSubmit((d) => save.mutate(d))} className="space-y-4 mt-2">
              <div className="grid grid-cols-6 gap-4">
                <Campo label="Razão social" className="col-span-4"><Input required maxLength={150} {...register("razaoSocial")} /></Campo>
                <Campo label="CNPJ" className="col-span-2"><Input {...register("cnpj")} /></Campo>
                <Campo label="Inscrição estadual" className="col-span-3"><Input {...register("inscricaoEstadual")} /></Campo>
                <Campo label="Contato" className="col-span-3"><Input maxLength={100} {...register("contato")} /></Campo>
                <Campo label="E-mail" className="col-span-3"><Input type="email" {...register("email")} /></Campo>
                <Campo label="Telefone" className="col-span-3"><Input maxLength={20} {...register("telefone")} /></Campo>
              </div>
              <EnderecoCampos />
              <div className="flex justify-end gap-2">
                <Button type="button" variant="outline" onClick={() => setOpen(false)}>Cancelar</Button>
                <Button type="submit" className="bg-blue-700 hover:bg-blue-800" disabled={save.isPending}>Salvar</Button>
              </div>
            </form>
          </FormProvider>
        </DialogContent>
      </Dialog>
    </div>
  );
}
