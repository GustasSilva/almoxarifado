package com.almoxarifado.shared.documento;

/**
 * Chave de acesso de NF-e e NFC-e: 44 posições.
 * UF(2) + AAMM(4) + CNPJ do emitente(14) + modelo(2) + série(3) + número(9) + tipo de emissão(1) + código(8) + dígito(1).
 * Com o CNPJ alfanumérico, as 12 primeiras posições do CNPJ aceitam letras (NT Conjunta 2025.001).
 */
public final class ChaveAcesso {

    private ChaveAcesso() {}

    public static boolean valida(String chave) {
        return chave != null
                && chave.matches("[0-9]{6}[0-9A-Z]{12}[0-9]{26}")
                && digito(chave.substring(0, 43)) == chave.charAt(43) - '0';
    }

    /**
     * Módulo 11 com pesos de 2 a 9, da direita para a esquerda; resto 0 ou 1 dá dígito 0.
     * Cada caractere vale o código ASCII menos 48: '0'..'9' valem 0..9 e 'A' vale 17.
     */
    public static int digito(String base43) {
        int soma = 0;
        int peso = 2;
        for (int i = base43.length() - 1; i >= 0; i--) {
            soma += (base43.charAt(i) - '0') * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    public static String cnpjEmitente(String chave) {
        return chave.substring(6, 20);
    }

    public static String modelo(String chave) {
        return chave.substring(20, 22);
    }

    /** Tira espaços e pontuação de uma chave colada do DANFE; letras viram maiúsculas. */
    public static String normalizar(String valor) {
        if (valor == null) return null;
        String limpo = valor.replaceAll("[^0-9A-Za-z]", "").toUpperCase(java.util.Locale.ROOT);
        return limpo.isEmpty() ? null : limpo;
    }
}
