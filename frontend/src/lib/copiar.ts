/**
 * Copia o texto. Na rede da loja o sistema abre por http, onde o navegador não oferece navigator.clipboard:
 * nesse caso usa a seleção de um campo temporário.
 */
export async function copiarTexto(texto: string): Promise<boolean> {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(texto);
      return true;
    }
  } catch {
    // permissão negada: tenta pelo campo
  }
  const campo = document.createElement("textarea");
  campo.value = texto;
  campo.style.position = "fixed";
  campo.style.opacity = "0";
  document.body.appendChild(campo);
  campo.select();
  const copiou = document.execCommand("copy");
  campo.remove();
  return copiou;
}
