import { Situacao, type Tom } from "@/components/situacao";
import { FormaPagamento, StatusVenda } from "@/types";

export const FORMAS: Record<FormaPagamento, string> = {
  DINHEIRO: "Dinheiro",
  PIX: "PIX",
  DEBITO: "Débito",
  CREDITO: "Crédito",
  PRAZO: "A prazo",
};

const STATUS: Record<StatusVenda, [string, Tom]> = {
  ORCAMENTO: ["Orçamento", "neutro"],
  CONFIRMADA: ["Confirmada", "atencao"],
  FATURADA: ["Faturada", "andamento"],
  ENTREGUE: ["Entregue", "feito"],
  CANCELADA: ["Cancelada", "feito"],
};

export function StatusVendaBadge({ status }: { status: StatusVenda }) {
  const [rotulo, tom] = STATUS[status];
  return <Situacao tom={tom}>{rotulo}</Situacao>;
}
