import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { Badge } from "@/components/ui/badge";
import { AmbienteFiscal, ConfiguracaoFiscal, NotaFiscalResumo, Page, StatusNotaFiscal } from "@/types";

const STATUS: Record<StatusNotaFiscal, { rotulo: string; classe: string }> = {
  PROCESSANDO: { rotulo: "Processando", classe: "bg-amber-100 text-amber-700 hover:bg-amber-100" },
  AUTORIZADA: { rotulo: "Autorizada", classe: "bg-emerald-100 text-emerald-700 hover:bg-emerald-100" },
  REJEITADA: { rotulo: "Rejeitada", classe: "bg-red-100 text-red-700 hover:bg-red-100" },
  CANCELADA: { rotulo: "Cancelada", classe: "bg-slate-200 text-slate-700 hover:bg-slate-200" },
};

export function StatusNotaBadge({ status }: { status: StatusNotaFiscal }) {
  const { rotulo, classe } = STATUS[status];
  return <Badge className={classe}>{rotulo}</Badge>;
}

/** Nota de teste não vale como documento: avisa sempre que não for produção. */
export function AmbienteBadge({ ambiente }: { ambiente: AmbienteFiscal }) {
  if (ambiente === "PRODUCAO") return null;
  return (
    <Badge variant="outline" className="border-amber-300 text-amber-700">
      {ambiente === "HOMOLOGACAO" ? "Homologação" : "Simulação"} · sem valor fiscal
    </Badge>
  );
}

export function useConfiguracaoFiscal() {
  return useQuery<ConfiguracaoFiscal>({
    queryKey: ["notas-fiscais", "configuracao"],
    queryFn: () => api.get("/api/notas-fiscais/configuracao").then((r) => r.data),
    staleTime: 5 * 60 * 1000,
  });
}

/** Notas da venda. Enquanto alguma está na SEFAZ, consulta de novo a cada 2 segundos. */
export function useNotasDaVenda(vendaId: number) {
  return useQuery<Page<NotaFiscalResumo>>({
    queryKey: ["notas-fiscais", "venda", vendaId],
    queryFn: () => api.get("/api/notas-fiscais", { params: { vendaId, size: 50 } }).then((r) => r.data),
    refetchInterval: (q) => (q.state.data?.content.some((n) => n.status === "PROCESSANDO") ? 2000 : false),
  });
}
