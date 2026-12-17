/** Etiqueta de preço: o sinal do sistema no menu e no login. */
export function Marca({ className = "size-7" }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" className={className} aria-hidden>
      <path className="fill-etiqueta" d="M2.5 5A2.5 2.5 0 0 1 5 2.500h7.100a2.500 2.500 0 0 1 1.770.730l7.400 7.400a2.500 2.500 0 0 1 0 3.540l-7.100 7.100a2.500 2.500 0 0 1-3.540 0l-7.400-7.400a2.500 2.500 0 0 1-.730-1.770z" />
      <circle className="fill-slate-900" cx="7.600" cy="7.600" r="1.700" />
    </svg>
  );
}
