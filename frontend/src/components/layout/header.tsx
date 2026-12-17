"use client";

import { useSyncExternalStore } from "react";
import { usePathname } from "next/navigation";
import Cookies from "js-cookie";

const PAGE_TITLES: Record<string, string> = {
  "/dashboard": "Início",
  "/dashboard/balcao": "Balcão",
  "/dashboard/caixa": "Caixa",
  "/dashboard/contas": "Contas a receber e a pagar",
  "/dashboard/mei": "Painel do MEI",
  "/dashboard/analise": "Análise de produtos",
  "/dashboard/compras": "Sugestão de compra",
  "/dashboard/vendas": "Vendas",
  "/dashboard/vendas/novo": "Novo orçamento",
  "/dashboard/notas-fiscais": "Notas fiscais",
  "/dashboard/produtos": "Produtos",
  "/dashboard/movimentacoes": "Movimentações",
  "/dashboard/entradas": "Entrada por XML",
  "/dashboard/inventario": "Inventário",
  "/dashboard/romaneios": "Romaneios",
  "/dashboard/categorias": "Categorias",
  "/dashboard/fornecedores": "Fornecedores",
  "/dashboard/clientes": "Clientes",
  "/dashboard/empresa": "Empresa",
};

/** E-mail gravado no token; no servidor não há cookie, então fica vazio. */
function emailDoToken() {
  try {
    const token = Cookies.get("token");
    if (!token) return "";
    const b64 = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
    return (JSON.parse(atob(b64)).sub as string | undefined) ?? "";
  } catch {
    return "";
  }
}

const semInscricao = () => () => {};

export function Header() {
  const pathname = usePathname();
  // Subpáginas (ex.: /dashboard/entradas/12) usam o título da página de cima
  const title = PAGE_TITLES[pathname] ?? PAGE_TITLES[pathname.replace(/\/[^/]+$/, "")] ?? "Início";
  const email = useSyncExternalStore(semInscricao, emailDoToken, () => "");

  return (
    <header className="flex shrink-0 items-end justify-between gap-4 px-8 pt-6 pb-2">
      <h1 className="text-[1.75rem] leading-9 font-semibold tracking-tight text-slate-900">{title}</h1>
      <p className="pb-1 text-sm text-slate-500">{email}</p>
    </header>
  );
}
