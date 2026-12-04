"use client";

import { useRouter } from "next/navigation";
import { FormVenda } from "@/components/venda/form-venda";

export default function NovoOrcamentoPage() {
  const router = useRouter();
  return <FormVenda onSalvo={(v) => router.replace(`/dashboard/vendas/${v.id}`)} />;
}
