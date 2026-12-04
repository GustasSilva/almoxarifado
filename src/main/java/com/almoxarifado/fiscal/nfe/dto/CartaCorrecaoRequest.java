package com.almoxarifado.fiscal.nfe.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CartaCorrecaoRequest(
        @NotBlank(message = "Informe a correção")
        @Size(min = 15, max = 1000, message = "A correção precisa ter de 15 a 1000 caracteres")
        String correcao
) {}
