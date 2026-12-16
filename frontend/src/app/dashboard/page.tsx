import { Acompanhar } from "@/components/inicio/acompanhar";
import { Vendas } from "@/components/inicio/vendas";

export default function InicioPage() {
  return (
    <div className="space-y-10">
      <Vendas />
      <Acompanhar />
    </div>
  );
}
