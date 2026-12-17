"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { zodResolver } from "@hookform/resolvers/zod";
import Cookies from "js-cookie";
import { toast } from "sonner";
import api from "@/lib/api";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Marca } from "@/components/marca";

const schema = z.object({
  email: z.string().email("E-mail inválido"),
  senha: z.string().min(1, "Senha obrigatória"),
});
type FormData = z.infer<typeof schema>;

export default function LoginPage() {
  const router = useRouter();
  const [loading, setLoading] = useState(false);

  const { register, handleSubmit, formState: { errors } } = useForm<FormData>({
    resolver: zodResolver(schema),
  });

  async function onSubmit(data: FormData) {
    setLoading(true);
    try {
      const res = await api.post("/api/auth/login", data);
      Cookies.set("token", res.data.token, { expires: 1 });
      router.push("/dashboard");
    } catch (e) {
      const status = (e as { response?: { status?: number } }).response?.status;
      toast.error(status === 401 ? "E-mail ou senha incorretos." : "Sem resposta do sistema. Tente de novo em instantes.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center p-6">
      <div className="w-full max-w-sm">
        <div className="mb-5 flex items-center gap-3">
          <Marca className="size-9" />
          <span className="text-2xl font-semibold tracking-tight text-slate-900">Almoxarifado</span>
        </div>
        <div className="rounded-lg bg-white p-6">
          <h1 className="mb-5 text-lg font-semibold text-slate-900">Entrar no sistema da loja</h1>
          <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
            <div className="space-y-1">
              <Label htmlFor="email">E-mail</Label>
              <Input id="email" type="email" placeholder="seu@email.com" {...register("email")} />
              {errors.email && <p className="text-xs text-red-700">{errors.email.message}</p>}
            </div>
            <div className="space-y-1">
              <Label htmlFor="senha">Senha</Label>
              <Input id="senha" type="password" placeholder="••••••••" {...register("senha")} />
              {errors.senha && <p className="text-xs text-red-700">{errors.senha.message}</p>}
            </div>
            <Button type="submit" className="h-10 w-full bg-blue-700 hover:bg-blue-800" disabled={loading}>
              {loading ? "Entrando..." : "Entrar"}
            </Button>
          </form>
        </div>
      </div>
    </main>
  );
}
