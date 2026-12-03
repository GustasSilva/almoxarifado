/** @type {import('next').NextConfig} */
const nextConfig = {
  // A imagem Docker usa o servidor enxuto; no desenvolvimento fica o padrão
  output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
};

export default nextConfig;
