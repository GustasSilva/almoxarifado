package com.almoxarifado.auth;

import com.almoxarifado.IntegracaoTest;
import com.almoxarifado.auth.entity.Perfil;
import com.almoxarifado.auth.entity.Usuario;
import com.almoxarifado.auth.repository.UsuarioRepository;
import com.almoxarifado.auth.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegracaoTest
class AutenticacaoTest {

    private static final String NOVO_ADMIN = """
            {"nome":"Novo","email":"novo@teste.com","senha":"senha-do-novo","perfil":"ADMIN"}
            """;

    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtService jwtService;
    @Value("${jwt.secret}") String segredo;

    @Test
    void cadastroPublicoNaoExiste() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(NOVO_ADMIN))
                .andExpect(status().isUnauthorized());

        assertThat(usuarioRepository.existsByEmail("novo@teste.com")).isFalse();
    }

    @Test
    void adminCriaUsuarioSemReceberSenhaNemToken() throws Exception {
        mvc.perform(post("/api/usuarios").header("Authorization", bearer(Perfil.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(NOVO_ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.perfil").value("ADMIN"))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.token").doesNotExist());

        mvc.perform(login("novo@teste.com", "senha-do-novo")).andExpect(status().isOk());
    }

    @Test
    void operadorNaoCriaUsuario() throws Exception {
        mvc.perform(post("/api/usuarios").header("Authorization", bearer(Perfil.OPERADOR))
                        .contentType(MediaType.APPLICATION_JSON).content(NOVO_ADMIN))
                .andExpect(status().isForbidden());

        assertThat(usuarioRepository.existsByEmail("novo@teste.com")).isFalse();
    }

    @Test
    void semTokenRecebe401() throws Exception {
        mvc.perform(get("/api/produtos")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenInvalidoRecebe401() throws Exception {
        mvc.perform(get("/api/produtos").header("Authorization", "Bearer lixo"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenExpiradoRecebe401() throws Exception {
        var usuario = criar(Perfil.ADMIN);
        var expirado = Jwts.builder()
                .subject(usuario.getEmail())
                .expiration(new Date(System.currentTimeMillis() - 1000))
                .signWith(Keys.hmacShaKeyFor(segredo.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mvc.perform(get("/api/produtos").header("Authorization", "Bearer " + expirado))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usuarioDesativadoPerdeOAcessoNaHora() throws Exception {
        var usuario = criar(Perfil.ADMIN);
        var token = "Bearer " + jwtService.gerarToken(usuario);
        mvc.perform(get("/api/produtos").header("Authorization", token)).andExpect(status().isOk());

        usuario.setAtivo(false);
        usuarioRepository.saveAndFlush(usuario);

        mvc.perform(get("/api/produtos").header("Authorization", token)).andExpect(status().isUnauthorized());
        mvc.perform(login(usuario.getEmail(), "senha-de-teste")).andExpect(status().isUnauthorized());
    }

    @Test
    void swaggerFicaDesligadoPorPadrao() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
    }

    private Usuario criar(Perfil perfil) {
        return usuarioRepository.saveAndFlush(Usuario.builder()
                .nome("Teste")
                .email(perfil.name().toLowerCase() + "@teste.com")
                .senha(passwordEncoder.encode("senha-de-teste"))
                .perfil(perfil)
                .build());
    }

    private String bearer(Perfil perfil) {
        return "Bearer " + jwtService.gerarToken(criar(perfil));
    }

    private org.springframework.test.web.servlet.RequestBuilder login(String email, String senha) {
        return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, senha));
    }
}
