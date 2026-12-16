import Link from "next/link";
import { cn } from "@/lib/utils";

/** Quadro branco da tela de início, com título e atalho opcionais. */
export function Cartao({ titulo, link, className, children }: {
  titulo?: string;
  link?: { href: string; texto: string };
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <div className={cn("rounded-xl border border-slate-200 bg-white p-5", className)}>
      {titulo && (
        <div className="mb-4 flex items-baseline justify-between gap-3">
          <h4 className="font-semibold text-slate-900">{titulo}</h4>
          {link && <Link href={link.href} className="shrink-0 text-sm text-blue-700 hover:underline">{link.texto}</Link>}
        </div>
      )}
      {children}
    </div>
  );
}
