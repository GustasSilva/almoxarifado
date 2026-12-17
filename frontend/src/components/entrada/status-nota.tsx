import { Situacao } from "@/components/situacao";
import { StatusNotaEntrada } from "@/types";

export function StatusNota({ status }: { status: StatusNotaEntrada }) {
  return status === "LANCADA"
    ? <Situacao tom="feito">Lançada</Situacao>
    : <Situacao tom="atencao">Falta lançar</Situacao>;
}
