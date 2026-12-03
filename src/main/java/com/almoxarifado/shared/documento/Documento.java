package com.almoxarifado.shared.documento;

import java.util.Locale;

/** CPF, CNPJ e inscrição estadual: guardados sem pontuação. O CNPJ pode ter letras nas 12 primeiras posições. */
public final class Documento {

    private Documento() {}

    /** Remove a pontuação e devolve null quando não sobra nada. */
    public static String normalizar(String valor) {
        if (valor == null) return null;
        String limpo = valor.replaceAll("[^0-9A-Za-z]", "").toUpperCase(Locale.ROOT);
        return limpo.isEmpty() ? null : limpo;
    }

    public static boolean cnpjValido(String cnpj) {
        return cnpj != null
                && cnpj.matches("[0-9A-Z]{12}[0-9]{2}")
                && !repetido(cnpj)
                && digito(cnpj, 12, 9) == cnpj.charAt(12) - '0'
                && digito(cnpj, 13, 9) == cnpj.charAt(13) - '0';
    }

    public static boolean cpfValido(String cpf) {
        return cpf != null
                && cpf.matches("[0-9]{11}")
                && !repetido(cpf)
                && digito(cpf, 9, 11) == cpf.charAt(9) - '0'
                && digito(cpf, 10, 11) == cpf.charAt(10) - '0';
    }

    public static String formatar(String documento) {
        if (documento == null) return null;
        return switch (documento.length()) {
            case 11 -> documento.replaceFirst("(.{3})(.{3})(.{3})(.{2})", "$1.$2.$3-$4");
            case 14 -> documento.replaceFirst("(.{2})(.{3})(.{3})(.{4})(.{2})", "$1.$2.$3/$4-$5");
            default -> documento;
        };
    }

    /** Módulo 11 sobre os primeiros caracteres, com pesos a partir de 2 da direita para a esquerda. */
    private static int digito(String doc, int tamanho, int pesoMaximo) {
        int soma = 0;
        int peso = 2;
        for (int i = tamanho - 1; i >= 0; i--) {
            soma += (doc.charAt(i) - '0') * peso;
            peso = peso == pesoMaximo ? 2 : peso + 1;
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    private static boolean repetido(String doc) {
        return doc.chars().distinct().count() == 1;
    }
}
