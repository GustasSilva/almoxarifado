import { cn } from "@/lib/utils";

/** feito: terminou, nada a fazer. neutro: parado, sem pressa. Os outros pedem que alguém olhe. */
export type Tom = "feito" | "neutro" | "andamento" | "atencao" | "problema";

const TONS: Record<Tom, string> = {
  feito: "text-slate-500",
  neutro: "bg-slate-200/80 text-slate-700",
  andamento: "bg-blue-100 text-blue-800",
  atencao: "bg-amber-100 text-amber-800",
  problema: "bg-red-100 text-red-800",
};

/** Situação de um registro. A cor fica para o que ainda pede algo: o que terminou é só texto. */
export function Situacao({ tom, className, children }: { tom: Tom; className?: string; children: React.ReactNode }) {
  return (
    <span
      className={cn(
        "inline-flex h-6 items-center align-middle gap-1 rounded-sm text-[0.8125rem] whitespace-nowrap",
        // Na tabela e nas fichas, o texto alinha com a coluna e o fundo passa para fora
        tom !== "feito" && "px-2 font-medium [dd_&]:-ml-2 [td_&]:-ml-2",
        TONS[tom], className
      )}
    >
      {children}
    </span>
  );
}
