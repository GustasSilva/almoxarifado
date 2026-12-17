"use client";

import { useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { mensagemErro } from "@/lib/erro";
import { formatarData, formatarDocumento, formatarMoeda } from "@/lib/formato";
import { ComprasDoAno, NotaEntrada, NotaEntradaResumo, Page } from "@/types";
import { Button } from "@/components/ui/button";
import { StatusNota } from "@/components/entrada/status-nota";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Upload } from "lucide-react";

export default function EntradasPage() {
  const qc = useQueryClient();
  const router = useRouter();
  const arquivos = useRef<HTMLInputElement>(null);
  const [page, setPage] = useState(0);
  const [enviando, setEnviando] = useState(false);
  const ano = new Date().getFullYear();

  const { data, isLoading } = useQuery<Page<NotaEntradaResumo>>({
    queryKey: ["notas-entrada", page],
    queryFn: () => api.get(`/api/notas-entrada?page=${page}&size=15`).then((r) => r.data),
  });

  const { data: compras } = useQuery<ComprasDoAno>({
    queryKey: ["compras-do-ano", ano],
    queryFn: () => api.get(`/api/notas-entrada/compras-do-ano?ano=${ano}`).then((r) => r.data),
  });

  /** Um arquivo por vez: a nota recusada não impede as outras. */
  async function importar(lista: FileList | null) {
    // Copia antes de limpar o campo: o FileList esvazia junto com ele
    const selecionados = Array.from(lista ?? []);
    if (selecionados.length === 0) return;
    setEnviando(true);
    const importadas: NotaEntrada[] = [];
    for (const arquivo of selecionados) {
      const corpo = new FormData();
      corpo.append("arquivo", arquivo);
      try {
        const { data: nota } = await api.post<NotaEntrada>("/api/notas-entrada", corpo);
        importadas.push(nota);
      } catch (e) {
        toast.error(`${arquivo.name}: ${mensagemErro(e, "não foi possível importar")}`, { duration: 10000 });
      }
    }
    setEnviando(false);
    if (arquivos.current) arquivos.current.value = "";
    qc.invalidateQueries({ queryKey: ["notas-entrada"] });
    qc.invalidateQueries({ queryKey: ["compras-do-ano"] });
    if (importadas.length === 1 && selecionados.length === 1) {
      router.push(`/dashboard/entradas/${importadas[0].id}`);
    } else if (importadas.length > 0) {
      toast.success(`${importadas.length} nota(s) importada(s). Confira cada uma para dar entrada no estoque.`);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex items-start justify-between gap-4">
        <div className="space-y-1">
          <p className="text-sm text-slate-500">
            Importe o XML da nota do fornecedor, confira os itens e lance no estoque.
          </p>
          {compras && (
            <p className="text-sm">
              Compras em {compras.ano}: <strong>{formatarMoeda(compras.valorTotal)}</strong>
              <span className="text-slate-500"> em {compras.quantidadeNotas} nota(s)</span>
            </p>
          )}
        </div>
        <input
          ref={arquivos}
          type="file"
          accept=".xml,text/xml,application/xml"
          multiple
          className="hidden"
          aria-label="Arquivos XML"
          onChange={(e) => importar(e.target.files)}
        />
        <Button onClick={() => arquivos.current?.click()} disabled={enviando} className="bg-blue-700 hover:bg-blue-800 shrink-0">
          <Upload size={16} className="mr-2" /> {enviando ? "Importando..." : "Importar XML"}
        </Button>
      </div>

      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Emissão</TableHead>
              <TableHead>Nota</TableHead>
              <TableHead>Fornecedor</TableHead>
              <TableHead className="text-right">Itens</TableHead>
              <TableHead className="text-right">Valor</TableHead>
              <TableHead>Situação</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Carregando...</TableCell></TableRow>
            )}
            {data?.content.length === 0 && (
              <TableRow><TableCell colSpan={7} className="text-center py-8 text-slate-400">Nenhuma nota importada.</TableCell></TableRow>
            )}
            {data?.content.map((n) => (
              <TableRow key={n.id}>
                <TableCell className="whitespace-nowrap">{formatarData(n.dataEmissao)}</TableCell>
                <TableCell className="font-mono text-sm">{n.numero}<span className="text-slate-400">/{n.serie}</span></TableCell>
                <TableCell>
                  <p className="font-medium text-sm">{n.fornecedorNome}</p>
                  <p className="text-xs text-slate-400">{formatarDocumento(n.fornecedorCnpj)}</p>
                </TableCell>
                <TableCell className="text-right">{n.quantidadeItens}</TableCell>
                <TableCell className="text-right">{formatarMoeda(n.valorTotal)}</TableCell>
                <TableCell><StatusNota status={n.status} /></TableCell>
                <TableCell className="text-right">
                  <Link href={`/dashboard/entradas/${n.id}`} className="text-sm text-blue-700 hover:underline">
                    {n.status === "PENDENTE" ? "Conferir e lançar" : "Ver"}
                  </Link>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>

      {data && data.totalPages > 1 && (
        <div className="flex justify-end gap-2">
          <Button variant="outline" size="sm" onClick={() => setPage((p) => p - 1)} disabled={page === 0}>Anterior</Button>
          <span className="text-sm text-slate-500 self-center">Página {page + 1} de {data.totalPages}</span>
          <Button variant="outline" size="sm" onClick={() => setPage((p) => p + 1)} disabled={page >= data.totalPages - 1}>Próxima</Button>
        </div>
      )}
    </div>
  );
}
