"use client";

import { useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import Cookies from "js-cookie";
import { cn } from "@/lib/utils";
import {
  Building2, ChartNoAxesCombined, ChevronRight, HandCoins, House, LogOut, Package, Receipt,
  ShoppingCart, Truck, Users, Wallet, type LucideIcon,
} from "lucide-react";

type Item = { href: string; label: string; icon: LucideIcon };

/** O que se usa o dia todo fica sempre à vista; o resto abre dentro do grupo. */
const DIA_A_DIA: Item[] = [
  { href: "/dashboard", label: "Início", icon: House },
  { href: "/dashboard/balcao", label: "Balcão", icon: ShoppingCart },
  { href: "/dashboard/vendas", label: "Vendas", icon: Receipt },
  { href: "/dashboard/caixa", label: "Caixa", icon: Wallet },
  { href: "/dashboard/contas", label: "Contas", icon: HandCoins },
  { href: "/dashboard/clientes", label: "Clientes", icon: Users },
];

const GRUPOS: { nome: string; icon: LucideIcon; itens: Omit<Item, "icon">[] }[] = [
  {
    nome: "Estoque", icon: Package, itens: [
      { href: "/dashboard/produtos", label: "Produtos" },
      { href: "/dashboard/categorias", label: "Categorias" },
      { href: "/dashboard/inventario", label: "Inventário" },
      { href: "/dashboard/movimentacoes", label: "Movimentações" },
      { href: "/dashboard/romaneios", label: "Romaneios" },
    ],
  },
  {
    nome: "Compras", icon: Truck, itens: [
      { href: "/dashboard/compras", label: "Sugestão de compra" },
      { href: "/dashboard/entradas", label: "Entrada por XML" },
      { href: "/dashboard/fornecedores", label: "Fornecedores" },
    ],
  },
  {
    nome: "Gestão", icon: ChartNoAxesCombined, itens: [
      { href: "/dashboard/analise", label: "Análise de produtos" },
      { href: "/dashboard/mei", label: "Painel do MEI" },
      { href: "/dashboard/notas-fiscais", label: "Notas fiscais" },
    ],
  },
];

const EMPRESA: Item = { href: "/dashboard/empresa", label: "Empresa", icon: Building2 };

const LINHA = "flex w-full items-center gap-3 rounded-md px-3 py-2 text-sm transition-colors focus-visible:outline-2 focus-visible:outline-blue-600";
const PARADO = "text-slate-600 hover:bg-slate-100 hover:text-slate-900";
const ATIVO = "bg-blue-50 font-medium text-blue-800";

function estaEm(pathname: string, href: string) {
  return pathname === href || (href !== "/dashboard" && pathname.startsWith(href + "/"));
}

export function Sidebar() {
  const pathname = usePathname();
  const router = useRouter();
  const grupoDaTela = GRUPOS.find((g) => g.itens.some((i) => estaEm(pathname, i.href)))?.nome ?? null;
  const [aberto, setAberto] = useState(grupoDaTela);
  const [ultimoGrupo, setUltimoGrupo] = useState(grupoDaTela);

  // Ao entrar numa tela de outro grupo (por um link da página, por exemplo), abre o grupo dela
  if (grupoDaTela !== ultimoGrupo) {
    setUltimoGrupo(grupoDaTela);
    if (grupoDaTela) setAberto(grupoDaTela);
  }

  function logout() {
    Cookies.remove("token");
    router.push("/login");
  }

  return (
    <aside className="sticky top-0 flex h-screen w-60 shrink-0 flex-col border-r border-slate-200 bg-white">
      <div className="flex h-14 shrink-0 items-center gap-3 px-6">
        <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-600" aria-hidden>
          <span className="text-xs font-bold text-white">A</span>
        </div>
        <span className="text-sm font-semibold tracking-tight text-slate-900">Almoxarifado</span>
      </div>

      <nav aria-label="Menu" className="flex-1 overflow-y-auto px-3 py-3">
        <ul className="space-y-0.5">
          {DIA_A_DIA.map((item) => <li key={item.href}><LinkMenu item={item} ativo={estaEm(pathname, item.href)} /></li>)}
        </ul>

        <ul className="mt-5 space-y-0.5 border-t border-slate-200 pt-5">
          {GRUPOS.map(({ nome, icon: Icon, itens }) => {
            const estaAberto = aberto === nome;
            return (
              <li key={nome}>
                <button
                  type="button" aria-expanded={estaAberto} aria-controls={`menu-${nome}`}
                  onClick={() => setAberto(estaAberto ? null : nome)}
                  className={cn(LINHA, PARADO, grupoDaTela === nome && "font-medium text-slate-900")}
                >
                  <Icon size={17} className="shrink-0" aria-hidden />
                  {nome}
                  <ChevronRight
                    size={15} aria-hidden
                    className={cn("ml-auto text-slate-400 transition-transform motion-reduce:transition-none", estaAberto && "rotate-90")}
                  />
                </button>
                <div
                  id={`menu-${nome}`}
                  className={cn(
                    "grid transition-[grid-template-rows,visibility] duration-200 motion-reduce:transition-none",
                    estaAberto ? "visible grid-rows-[1fr]" : "invisible grid-rows-[0fr]"
                  )}
                >
                  <ul className="ml-5 overflow-hidden border-l border-slate-200 pl-2">
                    {itens.map(({ href, label }) => {
                      const ativo = estaEm(pathname, href);
                      return (
                        <li key={href} className="pt-0.5">
                          <Link
                            href={href} aria-current={ativo ? "page" : undefined}
                            className={cn(LINHA, "py-1.5 focus-visible:-outline-offset-2", ativo ? ATIVO : PARADO)}
                          >
                            {label}
                          </Link>
                        </li>
                      );
                    })}
                  </ul>
                </div>
              </li>
            );
          })}
        </ul>
      </nav>

      <div className="space-y-0.5 border-t border-slate-200 p-3">
        <LinkMenu item={EMPRESA} ativo={estaEm(pathname, EMPRESA.href)} />
        <button type="button" onClick={logout} className={cn(LINHA, PARADO)}>
          <LogOut size={17} className="shrink-0" aria-hidden />
          Sair
        </button>
      </div>
    </aside>
  );
}

function LinkMenu({ item: { href, label, icon: Icon }, ativo }: { item: Item; ativo: boolean }) {
  return (
    <Link href={href} aria-current={ativo ? "page" : undefined} className={cn(LINHA, ativo ? ATIVO : PARADO)}>
      <Icon size={17} className="shrink-0" aria-hidden />
      {label}
    </Link>
  );
}
