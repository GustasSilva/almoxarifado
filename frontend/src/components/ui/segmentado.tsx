"use client";

import { cn } from "@/lib/utils";

/** Escolha de uma entre poucas opções que trocam o que a tela mostra. */
export function Segmentado<T extends string | null>({ rotulo, opcoes, valor, onChange, className }: {
  rotulo: string;
  opcoes: readonly (readonly [T, string])[];
  valor: T;
  onChange: (valor: T) => void;
  className?: string;
}) {
  return (
    <div role="group" aria-label={rotulo} className={cn("inline-flex flex-wrap rounded-md bg-slate-200/70 p-0.5", className)}>
      {opcoes.map(([v, nome]) => (
        <button
          key={nome} type="button" aria-pressed={valor === v} onClick={() => onChange(v)}
          className={cn(
            "rounded-[3px] px-3 py-1.5 text-sm transition-colors focus-visible:outline-2 focus-visible:outline-blue-600",
            valor === v ? "bg-white font-medium text-slate-900" : "text-slate-600 hover:text-slate-900"
          )}
        >
          {nome}
        </button>
      ))}
    </div>
  );
}
