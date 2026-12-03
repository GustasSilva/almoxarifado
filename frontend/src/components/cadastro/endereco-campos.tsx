"use client";

import { useFormContext } from "react-hook-form";
import { toast } from "sonner";
import { Endereco } from "@/types";
import { Input } from "@/components/ui/input";
import { Campo } from "./campo";

const ENDERECO_VAZIO: Endereco = {
  cep: "", logradouro: "", numero: "", complemento: "", bairro: "", municipio: "", codigoMunicipio: "", uf: "",
};

/** Troca os nulos da API por "" para os campos do formulário. */
export function enderecoParaForm(endereco?: Endereco | null): Endereco {
  const preenchidos = Object.entries(endereco ?? {}).filter(([, valor]) => valor != null);
  return { ...ENDERECO_VAZIO, ...Object.fromEntries(preenchidos) };
}

/** Campos de endereço. Ao digitar o CEP, completa o resto (inclusive o código IBGE) pelo ViaCEP. */
export function EnderecoCampos() {
  const { register, setValue } = useFormContext<{ endereco: Endereco }>();

  async function completarPeloCep(valor: string) {
    const cep = valor.replace(/\D/g, "");
    if (cep.length !== 8) return;
    try {
      const resposta = await fetch(`https://viacep.com.br/ws/${cep}/json/`);
      const dados = await resposta.json();
      if (dados.erro) {
        toast.error("CEP não encontrado");
        return;
      }
      if (dados.logradouro) setValue("endereco.logradouro", dados.logradouro.slice(0, 60));
      if (dados.bairro) setValue("endereco.bairro", dados.bairro.slice(0, 60));
      setValue("endereco.municipio", dados.localidade);
      setValue("endereco.codigoMunicipio", dados.ibge);
      setValue("endereco.uf", dados.uf);
    } catch {
      toast.error("Não foi possível consultar o CEP. Preencha o endereço à mão.");
    }
  }

  return (
    <div className="grid grid-cols-6 gap-4">
      <Campo label="CEP" className="col-span-2">
        <Input
          placeholder="00000-000"
          {...register("endereco.cep", { onChange: (e) => completarPeloCep(e.target.value) })}
        />
      </Campo>
      <Campo label="Logradouro" className="col-span-4"><Input maxLength={60} {...register("endereco.logradouro")} /></Campo>
      <Campo label="Número" className="col-span-2"><Input maxLength={10} {...register("endereco.numero")} /></Campo>
      <Campo label="Complemento" className="col-span-4"><Input maxLength={60} {...register("endereco.complemento")} /></Campo>
      <Campo label="Bairro" className="col-span-3"><Input maxLength={60} {...register("endereco.bairro")} /></Campo>
      <Campo label="Município" className="col-span-3"><Input maxLength={60} {...register("endereco.municipio")} /></Campo>
      <Campo label="UF" className="col-span-2"><Input maxLength={2} {...register("endereco.uf")} /></Campo>
      <Campo label="Código IBGE" className="col-span-4"><Input maxLength={7} {...register("endereco.codigoMunicipio")} /></Campo>
    </div>
  );
}
