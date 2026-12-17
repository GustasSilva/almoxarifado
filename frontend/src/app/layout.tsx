"use client";

import "./globals.css";
import { Archivo } from "next/font/google";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { Toaster } from "@/components/ui/sonner";
import { useState } from "react";
import NextTopLoader from "nextjs-toploader";

// O eixo de largura permite os preços estreitos sem uma segunda família
const archivo = Archivo({ subsets: ["latin"], axes: ["wdth"] });

export default function RootLayout({ children }: { children: React.ReactNode }) {
  const [queryClient] = useState(
    () => new QueryClient({ defaultOptions: { queries: { staleTime: 30_000, retry: 1 } } })
  );

  return (
    <html lang="pt-BR">
      <body className={`${archivo.className} antialiased`}>
        <QueryClientProvider client={queryClient}>
          <NextTopLoader color="#0c5b7f" showSpinner={false} />
          {children}
          <Toaster richColors position="top-right" />
        </QueryClientProvider>
      </body>
    </html>
  );
}
