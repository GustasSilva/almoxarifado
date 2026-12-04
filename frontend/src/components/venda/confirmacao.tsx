"use client";

import { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";

/** Pergunta antes de uma ação sem volta, sem o confirm() do navegador. */
export function Confirmacao({
  aberto, titulo, descricao, acao, perigo = false, ocupado = false, onConfirmar, onFechar, children,
}: {
  aberto: boolean;
  titulo: string;
  descricao?: string;
  acao: string;
  perigo?: boolean;
  ocupado?: boolean;
  onConfirmar: () => void;
  onFechar: () => void;
  children?: ReactNode;
}) {
  return (
    <Dialog open={aberto} onOpenChange={(a) => !a && onFechar()}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{titulo}</DialogTitle>
          {descricao && <DialogDescription>{descricao}</DialogDescription>}
        </DialogHeader>
        {children}
        <DialogFooter>
          <Button variant="outline" onClick={onFechar}>Voltar</Button>
          <Button
            className={perigo ? "bg-red-600 hover:bg-red-700" : "bg-blue-700 hover:bg-blue-800"}
            disabled={ocupado}
            onClick={onConfirmar}
          >
            {acao}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
