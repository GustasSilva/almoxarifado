"use client";

import { useEffect } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { FormProvider, useForm } from "react-hook-form";
import { AxiosError } from "axios";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarDocumento } from "@/lib/formato";
import { Empresa } from "@/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Campo } from "@/components/cadastro/campo";
import { EnderecoCampos, enderecoParaForm } from "@/components/cadastro/endereco-campos";

function paraForm(e?: Empresa | null): Empresa {
  return {
    razaoSocial: e?.razaoSocial ?? "", nomeFantasia: e?.nomeFantasia ?? "",
    cnpj: e ? formatarDocumento(e.cnpj) : "", inscricaoEstadual: e?.inscricaoEstadual ?? "",
    regime: e?.regime ?? "MEI", dataInicioAtividade: e?.dataInicioAtividade ?? "",
    telefone: e?.telefone ?? "", email: e?.email ?? "", endereco: enderecoParaForm(e?.endereco),
  };
}

export default function EmpresaPage() {
  const qc = useQueryClient();

  const { data, isLoading, isError } = useQuery<Empresa | null>({
    queryKey: ["empresa"],
    queryFn: () =>
      api.get("/api/empresa").then((r) => r.data).catch((e: AxiosError) => {
        if (e.response?.status === 404) return null; // ainda não cadastrada
        throw e;
      }),
  });

  const form = useForm<Empresa>({ defaultValues: paraForm() });
  const { register, handleSubmit, reset } = form;

  useEffect(() => {
    if (data) reset(paraForm(data));
  }, [data, reset]);

  const save = useMutation({
    mutationFn: (d: Empresa) => api.put("/api/empresa", d),
    onSuccess: () => {
      toast.success("Dados da empresa salvos!");
      qc.invalidateQueries({ queryKey: ["empresa"] });
    },
    onError: (e) => toast.error(mensagemErro(e)),
  });

  if (isLoading) return <p className="text-sm text-slate-400">Carregando...</p>;
  if (isError) return <p className="text-sm text-red-500">Não foi possível carregar os dados da empresa.</p>;

  return (
    <FormProvider {...form}>
      <form
        onSubmit={handleSubmit((d) => save.mutate(d))}
        className="max-w-3xl space-y-6 rounded-lg border bg-white p-6 shadow-xs"
      >
        <p className="text-sm text-slate-500">
          Dados do emitente, usados nos documentos. Só um administrador pode alterar.
        </p>
        <div className="grid grid-cols-6 gap-4">
          <Campo label="Razão social" className="col-span-3"><Input required maxLength={150} {...register("razaoSocial")} /></Campo>
          <Campo label="Nome fantasia" className="col-span-3"><Input maxLength={150} {...register("nomeFantasia")} /></Campo>
          <Campo label="CNPJ" className="col-span-3"><Input required {...register("cnpj")} /></Campo>
          <Campo label="Inscrição estadual" className="col-span-3"><Input {...register("inscricaoEstadual")} /></Campo>
          <Campo label="Regime tributário" className="col-span-3">
            <select {...register("regime")}>
              <option value="MEI">MEI (CRT 4)</option>
              <option value="SIMPLES_NACIONAL">Simples Nacional (CRT 1)</option>
              <option value="SIMPLES_EXCESSO">Simples, excesso de sublimite (CRT 2)</option>
              <option value="REGIME_NORMAL">Regime normal (CRT 3)</option>
            </select>
          </Campo>
          <Campo label="Início de atividade do CNPJ" className="col-span-3">
            <Input type="date" required {...register("dataInicioAtividade")} />
          </Campo>
          <Campo label="Telefone" className="col-span-3"><Input maxLength={20} {...register("telefone")} /></Campo>
          <Campo label="E-mail" className="col-span-3"><Input type="email" {...register("email")} /></Campo>
        </div>
        <EnderecoCampos />
        <div className="flex justify-end">
          <Button type="submit" className="bg-blue-700 hover:bg-blue-800" disabled={save.isPending}>
            {save.isPending ? "Salvando..." : "Salvar"}
          </Button>
        </div>
      </form>
    </FormProvider>
  );
}
