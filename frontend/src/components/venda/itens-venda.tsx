"use client";

import { useRef, useState } from "react";
import { AxiosError } from "axios";
import { toast } from "sonner";
import api from "@/lib/api";
import { formatarMoeda, formatarQuantidade } from "@/lib/formato";
import { Produto } from "@/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { ScanBarcode, Trash2 } from "lucide-react";

export interface ItemEditavel {
  produtoId: number;
  codigo: string;
  nome: string;
  unidade: string;
  quantidade: string;
  preco: string;
}

/** Aceita vírgula ou ponto; vazio ou inválido vira NaN. */
export function numero(texto: string) {
  return texto.trim() === "" ? NaN : Number(texto.replace(",", "."));
}

/** Número para o campo, com vírgula: 42.9 -> "42,90", 2 -> "2". */
export function paraCampo(valor: number, casas: "preco" | "quantidade") {
  return valor.toLocaleString("pt-BR", {
    useGrouping: false,
    minimumFractionDigits: casas === "preco" ? 2 : 0,
    maximumFractionDigits: casas === "preco" ? 4 : 3,
  });
}

export function totalItem(item: ItemEditavel) {
  const valor = numero(item.quantidade) * numero(item.preco);
  return Number.isFinite(valor) ? Math.round(valor * 100) / 100 : 0;
}

export function itensValidos(itens: ItemEditavel[]) {
  return itens.length > 0 && itens.every((i) => numero(i.quantidade) > 0 && numero(i.preco) >= 0);
}

function rotulo(p: Produto) {
  return `${p.codigo} — ${p.nome}`;
}

/**
 * Itens de uma venda: o leitor de código de barras digita e dá Enter; o nome se escolhe na lista.
 * Ler o mesmo produto de novo soma 1 na quantidade.
 */
export function ItensVenda({
  itens,
  onChange,
  produtos,
  autoFocus = false,
}: {
  itens: ItemEditavel[];
  onChange: (itens: ItemEditavel[]) => void;
  produtos: Produto[];
  autoFocus?: boolean;
}) {
  const [leitura, setLeitura] = useState("");
  const [buscando, setBuscando] = useState(false);
  const campo = useRef<HTMLInputElement>(null);
  const porId = new Map(produtos.map((p) => [p.id, p]));

  function adicionar(p: Produto) {
    if (!p.ativo) {
      toast.error(`${p.nome} está inativo.`);
      return;
    }
    const existente = itens.find((i) => i.produtoId === p.id);
    if (existente) {
      const soma = numero(existente.quantidade) + 1;
      onChange(itens.map((i) => (i === existente ? { ...i, quantidade: Number.isFinite(soma) ? paraCampo(soma, "quantidade") : "1" } : i)));
    } else {
      onChange([...itens, {
        produtoId: p.id, codigo: p.codigo, nome: p.nome, unidade: p.unidadeMedida,
        quantidade: "1", preco: p.precoVenda != null ? paraCampo(p.precoVenda, "preco") : "",
      }]);
    }
    setLeitura("");
    campo.current?.focus();
  }

  async function ler() {
    const valor = leitura.trim();
    if (!valor) return;
    const daLista = produtos.find((p) => rotulo(p) === valor);
    if (daLista) {
      adicionar(daLista);
      return;
    }
    setBuscando(true);
    try {
      const { data } = await api.get<Produto>(`/api/produtos/leitura/${encodeURIComponent(valor)}`);
      adicionar(data);
    } catch (e) {
      const status = (e as AxiosError).response?.status;
      toast.error(status === 404 ? `Nenhum produto com o código ${valor}.` : "Não foi possível buscar o produto.");
      setLeitura("");
    } finally {
      setBuscando(false);
    }
  }

  function alterar(indice: number, campo: "quantidade" | "preco", valor: string) {
    onChange(itens.map((i, n) => (n === indice ? { ...i, [campo]: valor } : i)));
  }

  return (
    <div className="space-y-3">
      <div className="relative">
        <ScanBarcode size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
        <Input
          ref={campo}
          autoFocus={autoFocus}
          className="pl-9 h-10"
          list="lista-produtos-venda"
          placeholder="Código de barras, código ou nome do produto"
          aria-label="Adicionar produto"
          value={leitura}
          disabled={buscando}
          onChange={(e) => {
            const valor = e.target.value;
            const escolhido = produtos.find((p) => rotulo(p) === valor);
            if (escolhido) adicionar(escolhido);
            else setLeitura(valor);
          }}
          onKeyDown={(e) => {
            if (e.key === "Enter") {
              e.preventDefault();
              ler();
            }
          }}
        />
        <datalist id="lista-produtos-venda">
          {produtos.filter((p) => p.ativo).map((p) => <option key={p.id} value={rotulo(p)} />)}
        </datalist>
      </div>

      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Produto</TableHead>
              <TableHead className="text-right">Disponível</TableHead>
              <TableHead className="w-28">Qtd</TableHead>
              <TableHead className="w-32">Preço</TableHead>
              <TableHead className="text-right">Total</TableHead>
              <TableHead className="w-10" />
            </TableRow>
          </TableHeader>
          <TableBody>
            {itens.length === 0 && (
              <TableRow>
                <TableCell colSpan={6} className="text-center py-8 text-slate-400">
                  Passe o código de barras ou digite o nome do produto.
                </TableCell>
              </TableRow>
            )}
            {itens.map((item, n) => {
              const disponivel = porId.get(item.produtoId)?.estoqueDisponivel;
              const falta = disponivel != null && numero(item.quantidade) > disponivel;
              return (
                <TableRow key={item.produtoId}>
                  <TableCell className="whitespace-normal">
                    <div className="font-medium">{item.nome}</div>
                    <div className="text-xs text-slate-500 font-mono">{item.codigo} · {item.unidade}</div>
                  </TableCell>
                  <TableCell className={`text-right font-mono ${falta ? "text-red-600 font-semibold" : "text-slate-500"}`}>
                    {formatarQuantidade(disponivel)}
                  </TableCell>
                  <TableCell>
                    <Input
                      inputMode="decimal"
                      aria-label={`Quantidade de ${item.codigo}`}
                      aria-invalid={!(numero(item.quantidade) > 0) || falta}
                      value={item.quantidade}
                      onChange={(e) => alterar(n, "quantidade", e.target.value)}
                    />
                  </TableCell>
                  <TableCell>
                    <Input
                      inputMode="decimal"
                      aria-label={`Preço de ${item.codigo}`}
                      aria-invalid={!(numero(item.preco) >= 0)}
                      placeholder="0,00"
                      value={item.preco}
                      onChange={(e) => alterar(n, "preco", e.target.value)}
                    />
                  </TableCell>
                  <TableCell className="text-right font-mono">{formatarMoeda(totalItem(item))}</TableCell>
                  <TableCell>
                    <Button
                      variant="ghost" size="sm" aria-label={`Tirar ${item.codigo}`}
                      onClick={() => onChange(itens.filter((_, i) => i !== n))}
                    >
                      <Trash2 size={14} className="text-slate-400" />
                    </Button>
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      </div>
    </div>
  );
}
