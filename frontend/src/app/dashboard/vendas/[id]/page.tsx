"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import api from "@/lib/api";
import { formatarData } from "@/lib/formato";
import { Venda } from "@/types";
import { DetalheVenda } from "@/components/venda/detalhe-venda";
import { FormVenda } from "@/components/venda/form-venda";
import { StatusVendaBadge } from "@/components/venda/rotulos";
import { Badge } from "@/components/ui/badge";
import { ArrowLeft } from "lucide-react";

export default function VendaPage() {
  const { id } = useParams<{ id: string }>();
  const qc = useQueryClient();
  const { data: venda, isLoading, isError } = useQuery<Venda>({
    queryKey: ["vendas", "detalhe", id],
    queryFn: () => api.get(`/api/vendas/${id}`).then((r) => r.data),
  });

  function atualizar(v: Venda) {
    qc.setQueryData(["vendas", "detalhe", id], v);
  }

  if (isLoading) return <p className="text-slate-400">Carregando...</p>;
  if (isError || !venda) return <p className="text-red-600">Venda não encontrada.</p>;

  const vencido = venda.status === "ORCAMENTO" && venda.validoAte != null
    && venda.validoAte < new Date().toLocaleDateString("sv-SE");

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <Link href="/dashboard/vendas" className="text-slate-500 hover:text-slate-800" aria-label="Voltar para vendas">
          <ArrowLeft size={18} />
        </Link>
        <h2 className="text-lg font-semibold" data-testid="titulo-venda">
          {venda.status === "ORCAMENTO" ? "Orçamento" : "Venda"} nº {venda.numero}
        </h2>
        <StatusVendaBadge status={venda.status} />
        {venda.balcao && <Badge variant="outline">Balcão</Badge>}
        {venda.status === "ORCAMENTO" && venda.validoAte && (
          <span className={`text-sm ${vencido ? "text-red-600" : "text-slate-500"}`}>
            {vencido ? "Venceu" : "Válido até"} {formatarData(venda.validoAte)}
          </span>
        )}
      </div>
      {venda.status === "ORCAMENTO"
        ? <FormVenda key={`${venda.id}-${venda.status}`} venda={venda} onSalvo={atualizar} />
        : <DetalheVenda venda={venda} onMudou={atualizar} />}
    </div>
  );
}
