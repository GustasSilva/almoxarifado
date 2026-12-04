"use client";

import { useEffect, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import api from "@/lib/api";
import { baixarArquivo } from "@/lib/baixar";
import { mensagemErro } from "@/lib/erro";
import { formatarChave, formatarDataHora, formatarMoeda } from "@/lib/formato";
import { NotaFiscal, NotaFiscalResumo, StatusNotaFiscal } from "@/types";
import { Confirmacao } from "@/components/venda/confirmacao";
import { AmbienteBadge, StatusNotaBadge, useNotasDaVenda } from "./rotulos";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { FileCode, FileDown, FilePen, Loader2, Mail, XCircle } from "lucide-react";

/** As NF-e da venda, com a situação na SEFAZ e o que dá para fazer com cada uma. */
export function NotasDaVenda({ vendaId }: { vendaId: number }) {
  const qc = useQueryClient();
  const { data } = useNotasDaVenda(vendaId);
  const anteriores = useRef<Record<number, StatusNotaFiscal>>({});

  // Avisa quando a SEFAZ responde e atualiza a venda e o estoque, que mudam na autorização
  useEffect(() => {
    if (!data) return;
    let mudou = false;
    for (const n of data.content) {
      if (anteriores.current[n.id] === "PROCESSANDO" && n.status !== "PROCESSANDO") {
        mudou = true;
        const qual = n.finalidade === "DEVOLUCAO" ? "NF-e de devolução" : "NF-e";
        if (n.status === "AUTORIZADA") toast.success(`${qual} nº ${n.numero} autorizada.`);
        else if (n.status === "REJEITADA") toast.error(`${qual} rejeitada: ${n.mensagem ?? "veja o motivo na nota."}`);
      }
      anteriores.current[n.id] = n.status;
    }
    if (mudou) {
      for (const k of ["vendas", "produtos-todos", "produtos", "movimentacoes", "dashboard", "caixa", "titulos"]) qc.invalidateQueries({ queryKey: [k] });
    }
  }, [data, qc]);

  if (!data || data.content.length === 0) return null;
  return (
    <section className="space-y-3" aria-label="Notas fiscais da venda">
      <h3 className="text-sm font-semibold text-slate-700">Notas fiscais</h3>
      {data.content.map((n) => <CartaoNota key={n.id} resumo={n} />)}
    </section>
  );
}

type Acao = "cancelar" | "carta" | "email" | null;

function CartaoNota({ resumo }: { resumo: NotaFiscalResumo }) {
  const qc = useQueryClient();
  const [acao, setAcao] = useState<Acao>(null);
  const [texto, setTexto] = useState("");

  // A situação faz parte da chave: quando a lista muda, o detalhe vem de novo
  const { data: nota } = useQuery<NotaFiscal>({
    queryKey: ["notas-fiscais", "detalhe", resumo.id, resumo.status],
    queryFn: () => api.get(`/api/notas-fiscais/${resumo.id}`).then((r) => r.data),
    // O e-mail sai logo depois da autorização: acompanha por uns instantes
    refetchInterval: (q) => {
      const n = q.state.data;
      return n?.status === "AUTORIZADA" && n.emailDestino && !n.emailEnviadoEm && n.autorizadaEm
        && Date.now() - Date.parse(n.autorizadaEm) < 2 * 60 * 1000 ? 3000 : false;
    },
  });

  function abrir(a: Exclude<Acao, null>) {
    setTexto(a === "email" ? (nota?.emailDestino ?? "") : "");
    setAcao(a);
  }

  const executar = useMutation({
    mutationFn: (tipo: Exclude<Acao, null>) => {
      const url = `/api/notas-fiscais/${resumo.id}`;
      switch (tipo) {
        case "cancelar": return api.post<NotaFiscal>(`${url}/cancelar`, { justificativa: texto.trim() });
        case "carta": return api.post<NotaFiscal>(`${url}/carta-correcao`, { correcao: texto.trim() });
        case "email": return api.post<NotaFiscal>(`${url}/email`, { email: texto.trim() || null });
      }
    },
    onSuccess: (_, tipo) => {
      toast.success({
        cancelar: "NF-e cancelada. O estoque voltou e o pedido está confirmado de novo.",
        carta: "Carta de correção registrada na SEFAZ.",
        email: "E-mail enviado.",
      }[tipo]);
      setAcao(null);
      for (const k of ["notas-fiscais", "vendas", "produtos-todos", "produtos", "movimentacoes", "dashboard", "caixa", "titulos"]) {
        qc.invalidateQueries({ queryKey: [k] });
      }
    },
    onError: (e) => toast.error(mensagemErro(e, "Não foi possível concluir")),
  });

  const devolucao = resumo.finalidade === "DEVOLUCAO";
  const titulo = (devolucao ? "NF-e de devolução" : "NF-e") + (resumo.numero ? ` nº ${resumo.numero}` : "");
  const tamanho = texto.trim().length;

  return (
    <div className="rounded-lg border bg-white p-4 shadow-xs text-sm space-y-3" data-testid={`nota-${resumo.id}`}>
      <div className="flex flex-wrap items-center gap-2">
        <span className="font-semibold">{titulo}</span>
        {resumo.serie != null && <span className="text-slate-500">série {resumo.serie}</span>}
        <StatusNotaBadge status={resumo.status} />
        <AmbienteBadge ambiente={resumo.ambiente} />
        <span className="ml-auto font-mono">{formatarMoeda(resumo.valorTotal)}</span>
      </div>

      {resumo.status === "PROCESSANDO" && (
        <p className="flex items-center gap-2 text-slate-600">
          <Loader2 size={14} className="animate-spin" />
          {resumo.mensagem ?? "Aguardando a SEFAZ."}
        </p>
      )}
      {resumo.status === "REJEITADA" && (
        <div className="rounded-md bg-red-50 p-3 text-red-800">
          <div className="font-medium">Motivo da rejeição</div>
          <div className="mt-1 whitespace-pre-wrap">{resumo.mensagem}</div>
          <div className="mt-2 text-xs text-red-700">
            Nada mudou no estoque. Corrija o cadastro e {devolucao ? "registre a devolução de novo" : "fature de novo"}.
          </div>
        </div>
      )}
      {resumo.chave && (
        <div className="text-slate-600">
          Chave <span className="font-mono text-xs text-slate-800">{formatarChave(resumo.chave)}</span>
          {nota?.protocolo && <> · protocolo <span className="font-mono text-xs">{nota.protocolo}</span></>}
        </div>
      )}
      {nota && (
        <div className="text-xs text-slate-500 space-y-0.5">
          <div>Pedida {formatarDataHora(nota.criadoEm)} por {nota.criadoPor}</div>
          {nota.autorizadaEm && <div>Autorizada {formatarDataHora(nota.autorizadaEm)}</div>}
          {nota.canceladaEm && <div>Cancelada {formatarDataHora(nota.canceladaEm)}</div>}
          {nota.emailEnviadoEm && <div>E-mail enviado {formatarDataHora(nota.emailEnviadoEm)}</div>}
        </div>
      )}

      {nota && nota.eventos.length > 0 && (
        <ul className="space-y-2 border-t pt-3">
          {nota.eventos.map((e) => (
            <li key={e.id} className="flex flex-wrap items-start gap-2">
              <div className="flex-1 min-w-60">
                <div className="font-medium">
                  {e.tipo === "CANCELAMENTO" ? "Cancelamento" : `Carta de correção${e.sequencia ? ` nº ${e.sequencia}` : ""}`}
                  <span className="ml-2 text-xs font-normal text-slate-500">{formatarDataHora(e.criadoEm)} · {e.criadoPor}</span>
                </div>
                <div className="text-slate-600 whitespace-pre-wrap">{e.texto}</div>
              </div>
              {e.temPdf && (
                <Button size="sm" variant="outline"
                  onClick={() => baixarArquivo(`/api/notas-fiscais/${resumo.id}/eventos/${e.id}/pdf`, `carta-correcao-${e.sequencia ?? e.id}.pdf`)}>
                  <FileDown size={14} className="mr-1" />PDF
                </Button>
              )}
              {e.temXml && (
                <Button size="sm" variant="outline"
                  onClick={() => baixarArquivo(`/api/notas-fiscais/${resumo.id}/eventos/${e.id}/xml`, `evento-${e.id}.xml`)}>
                  <FileCode size={14} className="mr-1" />XML
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}

      {nota && (resumo.status === "AUTORIZADA" || resumo.status === "CANCELADA") && (
        <div className="flex flex-wrap gap-2 border-t pt-3">
          {nota.temDanfe && resumo.status === "AUTORIZADA" && (
            <Button size="sm" variant="outline" onClick={() => baixarArquivo(`/api/notas-fiscais/${resumo.id}/danfe`, `danfe-${resumo.numero}.pdf`)}>
              <FileDown size={14} className="mr-1" />DANFE
            </Button>
          )}
          {nota.temXml && (
            <Button size="sm" variant="outline" onClick={() => baixarArquivo(`/api/notas-fiscais/${resumo.id}/xml`, `${resumo.chave}-nfe.xml`)}>
              <FileCode size={14} className="mr-1" />XML
            </Button>
          )}
          {resumo.status === "AUTORIZADA" && (
            <>
              <Button size="sm" variant="outline" onClick={() => abrir("email")}><Mail size={14} className="mr-1" />E-mail</Button>
              <Button size="sm" variant="outline" onClick={() => abrir("carta")}><FilePen size={14} className="mr-1" />Carta de correção</Button>
              {!devolucao && (
                <Button size="sm" variant="outline" className="text-red-700" onClick={() => abrir("cancelar")}>
                  <XCircle size={14} className="mr-1" />Cancelar NF-e
                </Button>
              )}
            </>
          )}
        </div>
      )}

      <Confirmacao
        aberto={acao === "cancelar"}
        titulo={`Cancelar a ${titulo}?`}
        descricao="Só até 24 horas depois da autorização. O estoque volta e o pedido fica confirmado de novo, com a reserva."
        acao="Cancelar NF-e" perigo ocupado={executar.isPending || tamanho < 15}
        onConfirmar={() => executar.mutate("cancelar")} onFechar={() => setAcao(null)}
      >
        <CampoTexto id="justificativa" rotulo="Motivo do cancelamento" valor={texto} onChange={setTexto} maximo={255} />
      </Confirmacao>

      <Confirmacao
        aberto={acao === "carta"}
        titulo="Carta de correção"
        descricao="Corrige dados como endereço, transporte ou descrição. Não corrige valor, quantidade, imposto, nem quem compra ou vende."
        acao="Enviar à SEFAZ" ocupado={executar.isPending || tamanho < 15}
        onConfirmar={() => executar.mutate("carta")} onFechar={() => setAcao(null)}
      >
        <CampoTexto id="correcao" rotulo="Correção" valor={texto} onChange={setTexto} maximo={1000} />
      </Confirmacao>

      <Confirmacao
        aberto={acao === "email"}
        titulo="Enviar DANFE e XML por e-mail"
        acao="Enviar" ocupado={executar.isPending || tamanho === 0}
        onConfirmar={() => executar.mutate("email")} onFechar={() => setAcao(null)}
      >
        <div className="space-y-1">
          <Label htmlFor="email-nota">E-mail</Label>
          <Input id="email-nota" type="email" value={texto} onChange={(e) => setTexto(e.target.value)} />
        </div>
      </Confirmacao>
    </div>
  );
}

function CampoTexto({ id, rotulo, valor, onChange, maximo }: {
  id: string; rotulo: string; valor: string; onChange: (v: string) => void; maximo: number;
}) {
  const tamanho = valor.trim().length;
  return (
    <div className="space-y-1">
      <Label htmlFor={id}>{rotulo}</Label>
      <textarea
        id={id} rows={3} maxLength={maximo} value={valor} onChange={(e) => onChange(e.target.value)}
        className="w-full rounded-md border border-input bg-transparent px-3 py-2 text-sm shadow-sm focus-visible:outline-none focus-visible:ring-1 focus-visible:ring-ring"
      />
      <p className={`text-xs ${tamanho < 15 ? "text-amber-700" : "text-slate-500"}`}>
        {tamanho < 15 ? `Mínimo de 15 caracteres (faltam ${15 - tamanho}).` : `${tamanho} de ${maximo} caracteres.`}
      </p>
    </div>
  );
}
