import { NextResponse } from "next/server";
import type { NextRequest } from "next/server";

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;

  // Sem NEXT_PUBLIC_API_URL (instalação com Docker), o navegador chama /api aqui e a chamada segue para a API.
  // Sem o Origin, a API trata como chamada interna e o CORS não se aplica.
  if (pathname.startsWith("/api/")) {
    const api = process.env.API_INTERNA ?? "http://localhost:8080";
    const headers = new Headers(request.headers);
    headers.delete("origin");
    return NextResponse.rewrite(new URL(pathname + search, api), { request: { headers } });
  }

  const token = request.cookies.get("token")?.value;
  const isLoginPage = request.nextUrl.pathname === "/login";

  if (!token && !isLoginPage) {
    return NextResponse.redirect(new URL("/login", request.url));
  }

  if (token && isLoginPage) {
    return NextResponse.redirect(new URL("/", request.url));
  }

  return NextResponse.next();
}

export const config = {
  matcher: ["/((?!_next/static|_next/image|favicon.ico|icon.svg).*)"],
};
