"use client";

import { useSyncExternalStore } from "react";
import { usePathname } from "next/navigation";
import { Bell } from "lucide-react";
import { Button } from "@/components/ui/button";
import Cookies from "js-cookie";

const PAGE_TITLES: Record<string, string> = {
  "/dashboard": "Dashboard",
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

function getInitials(email: string) {
  return email ? email.split("@")[0].slice(0, 2).toUpperCase() : "U";
}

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
  const title = PAGE_TITLES[pathname] ?? PAGE_TITLES[pathname.replace(/\/[^/]+$/, "")] ?? "Dashboard";
  const email = useSyncExternalStore(semInscricao, emailDoToken, () => "");
  const initials = getInitials(email);

  return (
    <header className="h-14 border-b border-slate-200 bg-white flex items-center justify-between px-6 sticky top-0 z-10 shrink-0">
      <h2 className="font-semibold text-slate-700">{title}</h2>
      <div className="flex items-center gap-3">
        <Button variant="ghost" size="icon" className="text-slate-400 hover:text-slate-600">
          <Bell size={17} />
        </Button>
        <div
          className="w-8 h-8 bg-blue-600 rounded-full flex items-center justify-center cursor-default"
          title={email}
        >
          <span className="text-white text-xs font-semibold leading-none">{initials}</span>
        </div>
      </div>
    </header>
  );
}
