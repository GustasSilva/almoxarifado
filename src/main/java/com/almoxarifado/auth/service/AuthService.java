package com.almoxarifado.auth.service;

import com.almoxarifado.auth.dto.AuthResponse;
import com.almoxarifado.auth.dto.LoginRequest;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.auth.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.senha())
        );

        var usuario = usuarioRepository.findByEmail(request.email()).orElseThrow();
        return AuthResponse.of(jwtService.gerarToken(usuario), usuario);
    }
}
