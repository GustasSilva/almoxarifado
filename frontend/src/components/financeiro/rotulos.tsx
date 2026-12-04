"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { Caixa, MeioPagamento, StatusTitulo, Titulo, TipoMovimentoCaixa } from "@/types";
import { Badge } from "@/components/ui/badge";
import { AlertTriangle } from "lucide-react";

export const MEIOS: Record<MeioPagamento, string> = {
  DINHEIRO: "Dinheiro",
  PIX: "PIX",
  DEBITO: "Débito",
  CREDITO: "Crédito",
  BOLETO: "Boleto",
  TRANSFERENCIA: "Transferência",
};

export const TIPOS_MOVIMENTO: Record<TipoMovimentoCaixa, string> = {
  VENDA: "Venda",
  RECEBIMENTO: "Recebimento",
  DEVOLUCAO: "Devolução",
  ESTORNO: "Estorno",
  SUPRIMENTO: "Suprimento",
  SANGRIA: "Sangria",
  PAGAMENTO: "Conta paga",
};

/** Caixa aberto agora, ou null. Muda com venda, recebimento e devolução: atualiza sozinho. */
export function useCaixaAtual() {
  return useQuery<Caixa | null>({
    queryKey: ["caixa", "atual"],
    queryFn: () => api.get("/api/caixa/atual").then((r) => r.data.caixa ?? null),
    refetchInterval: 30_000,
  });
}

/** Aviso para quem vai receber ou devolver dinheiro com o caixa fechado. */
export function AvisoCaixaFechado({ acao = "vender à vista" }: { acao?: string }) {
  const { data: caixa, isSuccess } = useCaixaAtual();
  if (!isSuccess || caixa) return null;
  return (
    <div role="status" className="flex items-center gap-2 rounded-md border border-amber-300 bg-amber-50 px-3 py-2 text-sm text-amber-900">
      <AlertTriangle size={16} className="shrink-0" />
      <span>
        O caixa está fechado. Para {acao}, <Link href="/dashboard/caixa" className="font-medium underline">abra o caixa</Link>.
      </span>
    </div>
  );
}

export function StatusTituloBadge({ titulo }: { titulo: Pick<Titulo, "status" | "vencido"> }) {
  const status: StatusTitulo = titulo.status;
  if (status === "ABERTO" && titulo.vencido) {
    return <Badge className="bg-red-100 text-red-800 hover:bg-red-100">Vencido</Badge>;
  }
  const estilos: Record<StatusTitulo, [string, string]> = {
    ABERTO: ["Em aberto", "bg-blue-100 text-blue-800 hover:bg-blue-100"],
    PAGO: ["Pago", "bg-emerald-100 text-emerald-800 hover:bg-emerald-100"],
    CANCELADO: ["Cancelado", "bg-slate-100 text-slate-600 hover:bg-slate-100"],
  };
  const [texto, classe] = estilos[status];
  return <Badge className={classe}>{texto}</Badge>;
}

/** "3/5" quando a conta tem mais de uma parcela. */
export function rotuloParcela(t: Pick<Titulo, "parcela" | "totalParcelas">) {
  return t.totalParcelas > 1 ? `${t.parcela}/${t.totalParcelas}` : "";
}
