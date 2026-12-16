package com.almoxarifado.fiscal.nfe.provedor;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.fiscal.nfe.repository.NotaFiscalRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/** Escolhe a API fiscal pelo FISCAL_PROVEDOR: focus, simulado ou vazio (emissão desligada). */
@Configuration
public class ProvedorFiscalConfig {

    @Bean
    ProvedorFiscal provedorFiscal(@Value("${fiscal.provedor:}") String provedor,
                                  @Value("${fiscal.focus.ambiente:homologacao}") String ambiente,
                                  @Value("${fiscal.focus.token:}") String token,
                                  RestClient.Builder builder, ObjectMapper json,
                                  NotaFiscalRepository notas) {
        return switch (provedor.trim().toLowerCase()) {
            case "focus" -> {
                var fabrica = new SimpleClientHttpRequestFactory();
                fabrica.setConnectTimeout(Duration.ofSeconds(10));
                fabrica.setReadTimeout(Duration.ofSeconds(60));
                yield new FocusNfeProvedor(builder.requestFactory(fabrica), ambienteFocus(ambiente), token, json);
            }
            case "simulado" -> new SimuladorFiscal(() -> notas.ultimoNumero(AmbienteFiscal.SIMULACAO));
            case "" -> new ProvedorDesligado();
            default -> throw new IllegalStateException("FISCAL_PROVEDOR desconhecido: " + provedor);
        };
    }

    private static AmbienteFiscal ambienteFocus(String valor) {
        return switch (valor.trim().toLowerCase()) {
            case "producao" -> AmbienteFiscal.PRODUCAO;
            case "homologacao" -> AmbienteFiscal.HOMOLOGACAO;
            default -> throw new IllegalStateException("FOCUS_AMBIENTE deve ser producao ou homologacao.");
        };
    }
}
