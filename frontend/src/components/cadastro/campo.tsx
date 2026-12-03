import { cn } from "@/lib/utils";

/** Rótulo com o campo dentro, para o clique no texto focar o campo. */
export function Campo({ label, className, children }: {
  label: string;
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <label className={cn("block space-y-1 text-sm font-medium", className)}>
      <span className="block">{label}</span>
      {children}
    </label>
  );
}
