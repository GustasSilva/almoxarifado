import { FaixaCompras, FaixaMei } from "@/types";
import { GRAFICO } from "@/lib/cores";
import { AlertTriangle, CheckCircle2, OctagonAlert } from "lucide-react";

/**
 * Cores de estado (fixas): a faixa pinta o preenchimento e o trilho é um tom mais claro da mesma cor.
 * Nunca só a cor: o estado vem sempre com ícone e texto.
 */
const CORES = {
  normal: { fill: GRAFICO.azul, trilho: GRAFICO.azulClaro },
  atencao: { fill: "#fbb315", trilho: "#feefc6" },
  perto: { fill: "#f18a59", trilho: "#fbe0d2" },
  passou: { fill: "#dc3c3d", trilho: "#f6d3d3" },
};

type Nivel = keyof typeof CORES;

export function nivelTeto(faixa: FaixaMei): Nivel {
  return faixa === "NORMAL" ? "normal" : faixa === "ATENCAO" ? "atencao" : faixa === "PERTO" ? "perto" : "passou";
}

export function nivelCompras(faixa: FaixaCompras): Nivel {
  return faixa === "NORMAL" ? "normal" : faixa === "ATENCAO" ? "atencao" : "passou";
}

export const ESTADO_TETO: Record<FaixaMei, string> = {
  NORMAL: "Dentro do limite",
  ATENCAO: "Já passou de 70% do limite",
  PERTO: "Perto do limite",
  PASSOU: "Passou do limite em até 20%",
  PASSOU_MUITO: "Passou do limite em mais de 20%",
};

/**
 * Medidor de uma razão contra um limite. A escala vai até `maximo`% e as marcas mostram os pontos de alerta.
 * Acima do máximo, a barra fica cheia e o número diz quanto passou.
 */
export function Medidor({
  percentual, nivel, marcas, maximo = 120, rotulo, alto = false,
}: {
  percentual: number;
  nivel: Nivel;
  marcas: number[];
  maximo?: number;
  rotulo: string;
  alto?: boolean;
}) {
  const cor = CORES[nivel];
  const largura = Math.max(0, Math.min(percentual, maximo)) / maximo * 100;
  return (
    <div>
      <div
        role="meter" aria-valuemin={0} aria-valuemax={maximo} aria-valuenow={Math.round(percentual * 10) / 10}
        aria-label={rotulo}
        className={`relative w-full rounded-full ${alto ? "h-4" : "h-2"}`}
        style={{ backgroundColor: cor.trilho }}
      >
        <div className="absolute inset-y-0 left-0 rounded-full" style={{ width: `${largura}%`, backgroundColor: cor.fill }} />
        {marcas.map((m) => (
          <span
            key={m} aria-hidden
            className="absolute -top-1 -bottom-1 w-px bg-slate-500"
            style={{ left: `${m / maximo * 100}%` }}
          />
        ))}
      </div>
      {alto && (
        <div className="relative mt-1 h-4 text-[11px] text-slate-500 tabular-nums" aria-hidden>
          {marcas.map((m) => (
            <span key={m} className="absolute -translate-x-1/2" style={{ left: `${m / maximo * 100}%` }}>{m}%</span>
          ))}
        </div>
      )}
    </div>
  );
}

export function IconeEstado({ nivel, className = "" }: { nivel: Nivel; className?: string }) {
  const cor = CORES[nivel].fill;
  if (nivel === "normal") return <CheckCircle2 size={18} className={className} style={{ color: "#0aac23" }} aria-hidden />;
  if (nivel === "passou") return <OctagonAlert size={18} className={className} style={{ color: cor }} aria-hidden />;
  return <AlertTriangle size={18} className={className} style={{ color: cor }} aria-hidden />;
}

export function formatarPercentual(valor?: number | null) {
  if (valor == null) return "—";
  return `${valor.toLocaleString("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 })}%`;
}
