import { useQuery } from "@tanstack/react-query";
import api from "@/lib/api";
import { Situacao, type Tom } from "@/components/situacao";
import { AmbienteFiscal, ConfiguracaoFiscal, NotaFiscalResumo, Page, StatusNotaFiscal } from "@/types";

const STATUS: Record<StatusNotaFiscal, [string, Tom]> = {
  PROCESSANDO: ["Processando", "andamento"],
  AUTORIZADA: ["Autorizada", "feito"],
  REJEITADA: ["Rejeitada", "problema"],
  CANCELADA: ["Cancelada", "feito"],
};

export function StatusNotaBadge({ status }: { status: StatusNotaFiscal }) {
  const [rotulo, tom] = STATUS[status];
  return <Situacao tom={tom}>{rotulo}</Situacao>;
}

/** Nota de teste não vale como documento: avisa sempre que não for produção. */
export function AmbienteBadge({ ambiente }: { ambiente: AmbienteFiscal }) {
  if (ambiente === "PRODUCAO") return null;
  return (
    <Situacao tom="atencao">
      {ambiente === "HOMOLOGACAO" ? "Homologação" : "Simulação"} · sem valor fiscal
    </Situacao>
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
