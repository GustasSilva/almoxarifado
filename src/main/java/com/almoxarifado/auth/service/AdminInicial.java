package com.almoxarifado.auth.service;

import com.almoxarifado.auth.dto.UsuarioRequest;
import com.almoxarifado.auth.entity.Perfil;
import com.almoxarifado.auth.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Cria o primeiro ADMIN a partir da configuração, somente quando ainda não existe nenhum usuário. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInicial implements ApplicationRunner {

    private static final int TAMANHO_MINIMO_SENHA = 8;

    private final UsuarioRepository usuarioRepository;
    private final UsuarioService usuarioService;

    @Value("${admin.email}")
    private String email;

    @Value("${admin.senha}")
    private String senha;

    @Override
    public void run(ApplicationArguments args) {
        if (usuarioRepository.count() > 0) {
            return;
        }
        if (email.isBlank() || senha.length() < TAMANHO_MINIMO_SENHA) {
            log.warn("Nenhum usuário cadastrado. Defina ADMIN_EMAIL e ADMIN_SENHA (mínimo de {} caracteres) e reinicie.",
                    TAMANHO_MINIMO_SENHA);
            return;
        }
        usuarioService.criar(new UsuarioRequest("Administrador", email, senha, Perfil.ADMIN));
        log.info("Primeiro usuário ADMIN criado.");
    }
}
