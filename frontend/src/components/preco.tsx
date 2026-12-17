import { cn } from "@/lib/utils";

const moeda = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });

/**
 * Valor escrito como na etiqueta da gôndola: reais grandes e estreitos, "R$" e centavos menores no alto.
 * Só para o número principal da tela; o tamanho vem do text-* de quem usa.
 */
export function Preco({ valor, className, ...props }: { valor: number } & React.ComponentProps<"span">) {
  return (
    <span className={cn("whitespace-nowrap font-bold leading-none tabular-nums font-stretch-[80%]", className)} {...props}>
      {moeda.formatToParts(valor).map((p, i) => {
        const pequeno = p.type === "currency" || p.type === "decimal" || p.type === "fraction";
        return pequeno
          ? <span key={i} className="align-[0.72em] text-[0.46em] font-semibold font-stretch-[90%]">{p.value}</span>
          : <span key={i} className={p.type === "literal" ? "text-[0.4em]" : undefined}>{p.value}</span>;
      })}
    </span>
  );
}
