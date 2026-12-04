/** Mostra CPF e CNPJ com pontuação; a API guarda sem. */
export function formatarDocumento(doc?: string | null) {
  if (!doc) return "-";
  if (doc.length === 11) return doc.replace(/(.{3})(.{3})(.{3})(.{2})/, "$1.$2.$3-$4");
  if (doc.length === 14) return doc.replace(/(.{2})(.{3})(.{3})(.{4})(.{2})/, "$1.$2.$3/$4-$5");
  return doc;
}

export function formatarMoeda(valor?: number | null) {
  if (valor == null) return "-";
  return valor.toLocaleString("pt-BR", {
    style: "currency", currency: "BRL", minimumFractionDigits: 2, maximumFractionDigits: 4,
  });
}

/** Para register(): campo numérico vazio vira null em vez de 0. */
export const numeroOuNulo = {
  setValueAs: (v: unknown) => (v === "" || v == null ? null : Number(v)),
};

/** Data sem hora (2027-03-10) em dd/mm/aaaa, sem passar pelo fuso. */
export function formatarData(data?: string | null) {
  if (!data) return "-";
  const [ano, mes, dia] = data.slice(0, 10).split("-");
  return `${dia}/${mes}/${ano}`;
}

export function formatarDataHora(dataHora?: string | null) {
  if (!dataHora) return "-";
  return new Date(dataHora).toLocaleString("pt-BR", { dateStyle: "short", timeStyle: "short" });
}

/** Chave de acesso em blocos de 4, como no DANFE. */
export function formatarChave(chave: string) {
  return chave.replace(/(\d{4})(?=\d)/g, "$1 ");
}

/** Quantidade sem zeros sobrando: 2.0000 -> 2, 12.5 -> 12,5. */
export function formatarQuantidade(valor?: number | null) {
  if (valor == null) return "-";
  return valor.toLocaleString("pt-BR", { maximumFractionDigits: 4 });
}
