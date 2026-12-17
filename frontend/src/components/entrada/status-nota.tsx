import { Badge } from "@/components/ui/badge";
import { StatusNotaEntrada } from "@/types";

export function StatusNota({ status }: { status: StatusNotaEntrada }) {
  return status === "LANCADA"
    ? <Badge className="bg-emerald-100 text-emerald-700 hover:bg-emerald-100">Lançada</Badge>
    : <Badge className="bg-amber-100 text-amber-700 hover:bg-amber-100">Falta lançar</Badge>;
}
