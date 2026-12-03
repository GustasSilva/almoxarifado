import { AxiosError } from "axios";

/** Mensagem da API: a do primeiro campo inválido ou a da regra de negócio. */
export function mensagemErro(erro: unknown, padrao = "Erro ao salvar") {
  const dados = (erro as AxiosError<{ detail?: string; campos?: Record<string, string> }>).response?.data;
  const campos = Object.values(dados?.campos ?? {});
  return campos[0] ?? dados?.detail ?? padrao;
}
