package com.almoxarifado.fiscal.nfe.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelamentoRequest(
        @NotBlank(message = "Informe o motivo do cancelamento")
        @Size(min = 15, max = 255, message = "O motivo precisa ter de 15 a 255 caracteres")
        String justificativa
) {}
