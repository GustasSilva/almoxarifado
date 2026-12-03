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
