import Link from "next/link";
import { cn } from "@/lib/utils";

/** Superfície branca dividida em colunas: assuntos vizinhos dividem o mesmo quadro, separados só por uma linha. */
export function Quadro({ className, children }: { className?: string; children: React.ReactNode }) {
  return (
    <div className={cn("grid divide-slate-200 rounded-lg bg-white py-6 max-lg:gap-y-6 max-lg:divide-y lg:divide-x", className)}>
      {children}
    </div>
  );
}

/** Um assunto dentro do quadro, com título e atalho opcionais. */
export function Parte({ titulo, link, children }: {
  titulo: string;
  link?: { href: string; texto: string };
  children: React.ReactNode;
}) {
  return (
    <div className="min-w-0 px-6 max-lg:pb-6 max-lg:last:pb-0">
      <div className="mb-4 flex items-baseline justify-between gap-3">
        <h3 className="font-semibold text-slate-900">{titulo}</h3>
        {link && <Link href={link.href} className="shrink-0 text-sm text-blue-700 hover:underline">{link.texto}</Link>}
      </div>
      {children}
    </div>
  );
}
