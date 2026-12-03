package com.almoxarifado.shared.documento;

public final class Texto {

    private Texto() {}

    /** Formulários mandam "" para campo não preenchido; no banco isso é null. */
    public static String vazioParaNulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
