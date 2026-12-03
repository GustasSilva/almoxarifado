package com.almoxarifado.shared.documento;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Código de barras GTIN-8, 12, 13 ou 14, com dígito verificador. Nulo é aceito; combine com @NotNull se for obrigatório. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Gtin.Validador.class)
public @interface Gtin {

    String message() default "Código de barras inválido";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<Gtin, String> {
        @Override
        public boolean isValid(String valor, ConstraintValidatorContext context) {
            return valor == null || valido(valor);
        }

        private static boolean valido(String gtin) {
            if (!gtin.matches("\\d{8}|\\d{12,14}")) return false;
            int soma = 0;
            for (int i = gtin.length() - 2, peso = 3; i >= 0; i--, peso = 4 - peso) {
                soma += (gtin.charAt(i) - '0') * peso;
            }
            return (10 - soma % 10) % 10 == gtin.charAt(gtin.length() - 1) - '0';
        }
    }
}
