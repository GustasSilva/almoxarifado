package com.almoxarifado.fiscal.nfe.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** Sem e-mail, vai para o do cliente. */
public record EmailRequest(
        @Email(message = "E-mail inválido")
        @Size(max = 150)
        String email
) {}
