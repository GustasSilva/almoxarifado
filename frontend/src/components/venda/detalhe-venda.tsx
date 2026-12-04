"use client";

import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { baixarArquivo } from "@/lib/baixar";
import { mensagemErro } from "@/lib/erro";
import { formatarChave, formatarDataHora, formatarDocumento, formatarMoeda, formatarQuantidade } from "@/lib/formato";
import { Venda } from "@/types";
import { numero } from "./itens-venda";
import { Confirmacao } from "./confirmacao";
import { FORMAS } from "./rotulos";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { FileDown, FileText, PackageCheck, Receipt, Undo2, XCircle } from "lucide-react";

type Acao = "faturar" | "nota" | "cancelar" | "entregar" | "devolver" | null;

/** Pedido confirmado em diante: o que foi vendido, em que pé está e o que ainda se pode fazer. */
export function DetalheVenda({ venda, onMudou }: { venda: Venda; onMudou: (v: Venda) => void }) {
  const qc = useQueryClient();
  const [acao, setAcao] = useState<Acao>(null);
  const [chave, setChave] = useState("");
  const [devolucao, setDevolucao] = useState<Record<number, string>>({});
  const [motivo, setMotivo] = useState("");

  const paraCnpj = venda.cliente?.cpfCnpj?.length === 14;
  const faturada = venda.status === "FATURADA" || venda.status === "ENTREGUE";

  function fechar() {
    setAcao(null);
    setChave("");
    setDevolucao({});
    setMotivo("");
  }

  const executar = useMutation({
    mutationFn: (tipo: Exclude<Acao, null>) => {
      const url = `/api/vendas/${venda.id}`;
      switch (tipo) {
        case "faturar": return api.post<Venda>(`${url}/faturar`, { chaveNota: chave.trim() || null });
        case "nota": return api.post<Venda>(`${url}/nota`, { chaveNota: chave.trim() });
        case "cancelar": return api.post<Venda>(`${url}/cancelar`);
        case "entregar": return api.post<Venda>(`${url}/entregar`);
        case "devolver": return api.post<Venda>(`${url}/devolucao`, {
          motivo: motivo.trim() || null,
          itens: Object.entries(devolucao)
            .filter(([, q]) => q.trim() !== "")
            .map(([id, q]) => ({ vendaItemId: Number(id), quantidade: numero(q) })),
        });
      }
    },
    onSuccess: ({ data }, tipo) => {
      const mensagens = {
        faturar: `Venda nº ${data.numero} faturada. Estoque baixado.`,
        nota: "Nota registrada na venda.",
        cancelar: "Pedido cancelado. A reserva voltou para o estoque.",
        entregar: "Entrega registrada.",
        devolver: "Devolução registrada. Os itens voltaram para o estoque.",
      };
      toast.success(mensagens[tipo]);
      fechar();
      for (const k of ["vendas", "produtos-todos", "produtos", "movimentacoes", "dashboard"]) qc.invalidateQueries({ queryKey: [k] });
      onMudou(data);
    },
    onError: (e) => toast.error(mensagemErro(e, "Não foi possível concluir")),
  });

  const pedidosDevolucao = Object.entries(devolucao).filter(([, q]) => q.trim() !== "");
  const devolucaoValida = pedidosDevolucao.length > 0 && pedidosDevolucao.every(([id, q]) => {
    const item = venda.itens.find((i) => i.id === Number(id));
    return item != null && numero(q) > 0 && numero(q) <= item.quantidade - item.quantidadeDevolvida;
  });

  return (
    <div className="space-y-6">
      <div className="grid gap-4 rounded-lg border bg-white p-4 shadow-xs text-sm md:grid-cols-2 lg:grid-cols-4">
        <Info rotulo="Cliente">
          {venda.cliente
            ? <>{venda.cliente.nome}{venda.cliente.cpfCnpj && <div className="text-slate-500">{formatarDocumento(venda.cliente.cpfCnpj)}</div>}</>
            : "Consumidor não identificado"}
        </Info>
        <Info rotulo="Pagamento">
          {FORMAS[venda.formaPagamento]}{venda.prazoDias != null && ` em ${venda.prazoDias} dias`}
        </Info>
        <Info rotulo="Nota">
          {venda.documento === "NOTA_EXTERNA" && venda.chaveNota
            ? <span className="font-mono text-xs">{formatarChave(venda.chaveNota)}</span>
            : venda.documento === "SEM_NOTA" ? "Sem nota" : "—"}
        </Info>
        <Info rotulo="Histórico">
          <div>Criada {formatarDataHora(venda.criadoEm)} por {venda.criadoPor}</div>
          {venda.confirmadoEm && <div>Confirmada {formatarDataHora(venda.confirmadoEm)}</div>}
          {venda.faturadoEm && <div>Faturada {formatarDataHora(venda.faturadoEm)}</div>}
          {venda.entregueEm && <div>Entregue {formatarDataHora(venda.entregueEm)}</div>}
          {venda.canceladoEm && <div>Cancelada {formatarDataHora(venda.canceladoEm)}</div>}
        </Info>
        {venda.observacao && <div className="md:col-span-2 lg:col-span-4"><Info rotulo="Observação">{venda.observacao}</Info></div>}
      </div>

      <div className="rounded-lg border bg-white shadow-xs">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Código</TableHead>
              <TableHead>Produto</TableHead>
              <TableHead className="text-right">Qtd</TableHead>
              <TableHead>UN</TableHead>
              <TableHead className="text-right">Preço</TableHead>
              <TableHead className="text-right">Total</TableHead>
              {faturada && <TableHead className="text-right">Devolvido</TableHead>}
            </TableRow>
          </TableHeader>
          <TableBody>
            {venda.itens.map((i) => (
              <TableRow key={i.id}>
                <TableCell className="font-mono text-sm">{i.produto.codigo}</TableCell>
                <TableCell className="font-medium whitespace-normal">{i.produto.nome}</TableCell>
                <TableCell className="text-right font-mono">{formatarQuantidade(i.quantidade)}</TableCell>
                <TableCell>{i.produto.unidadeMedida}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(i.precoUnitario)}</TableCell>
                <TableCell className="text-right font-mono">{formatarMoeda(i.valorTotal)}</TableCell>
                {faturada && (
                  <TableCell className="text-right font-mono text-slate-500">
                    {i.quantidadeDevolvida > 0 ? formatarQuantidade(i.quantidadeDevolvida) : ""}
                  </TableCell>
                )}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>

      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="text-sm text-slate-600 space-y-1">
          {venda.desconto > 0 && (
            <div>Subtotal {formatarMoeda(venda.subtotal)} · desconto −{formatarMoeda(venda.desconto)}</div>
          )}
          <div className="text-lg font-bold text-slate-900">Total <span className="font-mono">{formatarMoeda(venda.total)}</span></div>
          {venda.valorDevolvido > 0 && <div className="text-amber-700">Devolvido {formatarMoeda(venda.valorDevolvido)}</div>}
        </div>
        <div className="flex flex-wrap gap-2">
          {venda.status !== "CANCELADA" && !venda.balcao && (
            <Button variant="outline" onClick={() => baixarArquivo(`/api/vendas/${venda.id}/pdf`, `pedido-${venda.numero}.pdf`)}>
              <FileDown size={16} className="mr-2" />Separação e entrega (PDF)
            </Button>
          )}
          {venda.status === "CONFIRMADA" && (
            <>
              <Button variant="outline" onClick={() => setAcao("cancelar")}><XCircle size={16} className="mr-2" />Cancelar pedido</Button>
              <Button className="bg-blue-700 hover:bg-blue-800" onClick={() => setAcao("faturar")}>
                <Receipt size={16} className="mr-2" />Faturar
              </Button>
            </>
          )}
          {faturada && venda.documento === "SEM_NOTA" && (
            <Button variant="outline" onClick={() => setAcao("nota")}><FileText size={16} className="mr-2" />Informar nota</Button>
          )}
          {faturada && (
            <Button variant="outline" onClick={() => setAcao("devolver")}><Undo2 size={16} className="mr-2" />Devolução</Button>
          )}
          {venda.status === "FATURADA" && (
            <Button className="bg-emerald-600 hover:bg-emerald-700" onClick={() => setAcao("entregar")}>
              <PackageCheck size={16} className="mr-2" />Marcar entregue
            </Button>
          )}
        </div>
      </div>

      <Confirmacao
        aberto={acao === "faturar"}
        titulo={`Faturar a venda nº ${venda.numero}`}
        descricao="O estoque físico baixa agora e a reserva sai. Se a nota foi emitida fora do sistema, informe a chave."
        acao="Faturar" ocupado={executar.isPending}
        onConfirmar={() => executar.mutate("faturar")} onFechar={fechar}
      >
        <CampoChave chave={chave} onChange={setChave} obrigatoria={paraCnpj} />
      </Confirmacao>

      <Confirmacao
        aberto={acao === "nota"}
        titulo="Informar a nota emitida"
        descricao="Liga a nota a esta venda. O estoque não muda: a baixa já aconteceu no faturamento."
        acao="Salvar chave" ocupado={executar.isPending || chave.trim() === ""}
        onConfirmar={() => executar.mutate("nota")} onFechar={fechar}
      >
        <CampoChave chave={chave} onChange={setChave} obrigatoria />
      </Confirmacao>

      <Confirmacao
        aberto={acao === "cancelar"}
        titulo={`Cancelar o pedido nº ${venda.numero}?`}
        descricao="A reserva volta a ficar disponível para venda."
        acao="Cancelar pedido" perigo ocupado={executar.isPending}
        onConfirmar={() => executar.mutate("cancelar")} onFechar={fechar}
      />

      <Confirmacao
        aberto={acao === "entregar"}
        titulo={`Entregar o pedido nº ${venda.numero}?`}
        acao="Marcar entregue" ocupado={executar.isPending}
        onConfirmar={() => executar.mutate("entregar")} onFechar={fechar}
      />

      <Confirmacao
        aberto={acao === "devolver"}
        titulo="Devolução do cliente"
        descricao="Informe quanto voltou de cada item. O que voltar entra de novo no estoque."
        acao="Registrar devolução" ocupado={executar.isPending || !devolucaoValida}
        onConfirmar={() => executar.mutate("devolver")} onFechar={fechar}
      >
        <div className="space-y-2">
          {venda.itens.map((i) => {
            const resta = i.quantidade - i.quantidadeDevolvida;
            return (
              <div key={i.id} className="flex items-center gap-3">
                <div className="flex-1 text-sm">
                  <div className="font-medium">{i.produto.nome}</div>
                  <div className="text-xs text-slate-500">pode voltar até {formatarQuantidade(resta)} {i.produto.unidadeMedida}</div>
                </div>
                <Input
                  className="w-24" inputMode="decimal" disabled={resta <= 0}
                  aria-label={`Devolver de ${i.produto.codigo}`}
                  value={devolucao[i.id] ?? ""}
                  onChange={(e) => setDevolucao((d) => ({ ...d, [i.id]: e.target.value }))}
                />
              </div>
            );
          })}
          <div className="space-y-1 pt-2">
            <Label htmlFor="motivo">Motivo</Label>
            <Input id="motivo" maxLength={300} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
          </div>
          {venda.documento === "NOTA_EXTERNA" && (
            <p className="text-xs text-amber-700">A venda teve nota: a nota de devolução também é emitida fora do sistema.</p>
          )}
        </div>
      </Confirmacao>
    </div>
  );
}

function Info({ rotulo, children }: { rotulo: string; children: React.ReactNode }) {
  return (
    <div>
      <div className="text-xs font-medium uppercase tracking-wide text-slate-400">{rotulo}</div>
      <div className="mt-1 text-slate-800">{children}</div>
    </div>
  );
}

function CampoChave({ chave, onChange, obrigatoria }: { chave: string; onChange: (v: string) => void; obrigatoria: boolean }) {
  return (
    <div className="space-y-1">
      <Label htmlFor="chave-nota">Chave da nota {obrigatoria ? "" : "(opcional)"}</Label>
      <Input
        id="chave-nota" className="font-mono text-xs" placeholder="44 caracteres do DANFE"
        value={chave} onChange={(e) => onChange(e.target.value)}
      />
      {obrigatoria && !chave.trim() && <p className="text-xs text-amber-700">Venda para CNPJ precisa de nota.</p>}
    </div>
  );
}
