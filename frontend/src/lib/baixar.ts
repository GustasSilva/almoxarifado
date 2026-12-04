import api from "@/lib/api";

/** Baixa um arquivo da API com o token e entrega ao navegador com o nome dado. */
export async function baixarArquivo(url: string, nome: string) {
  const res = await api.get(url, { responseType: "blob" });
  const link = URL.createObjectURL(res.data);
  const a = document.createElement("a");
  a.href = link;
  a.download = nome;
  a.click();
  URL.revokeObjectURL(link);
}
