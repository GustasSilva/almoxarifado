import { Badge } from "@/components/ui/badge";
import { FormaPagamento, StatusVenda } from "@/types";

export const FORMAS: Record<FormaPagamento, string> = {
  DINHEIRO: "Dinheiro",
  PIX: "PIX",
  DEBITO: "Débito",
  CREDITO: "Crédito",
  PRAZO: "A prazo",
};

const STATUS: Record<StatusVenda, { rotulo: string; classe: string }> = {
  ORCAMENTO: { rotulo: "Orçamento", classe: "bg-slate-100 text-slate-700 hover:bg-slate-100" },
  CONFIRMADA: { rotulo: "Confirmada", classe: "bg-amber-100 text-amber-700 hover:bg-amber-100" },
  FATURADA: { rotulo: "Faturada", classe: "bg-blue-100 text-blue-700 hover:bg-blue-100" },
  ENTREGUE: { rotulo: "Entregue", classe: "bg-emerald-100 text-emerald-700 hover:bg-emerald-100" },
  CANCELADA: { rotulo: "Cancelada", classe: "bg-red-100 text-red-700 hover:bg-red-100" },
};

export function StatusVendaBadge({ status }: { status: StatusVenda }) {
  const { rotulo, classe } = STATUS[status];
  return <Badge className={classe}>{rotulo}</Badge>;
}
