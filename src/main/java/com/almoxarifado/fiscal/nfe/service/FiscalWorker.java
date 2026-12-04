package com.almoxarifado.fiscal.nfe.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Liga o {@link ProcessadorFiscal} no relógio. Nos testes fica desligado e o ciclo roda à mão. */
@Configuration
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(name = "fiscal.worker.ativo", havingValue = "true", matchIfMissing = true)
public class FiscalWorker {

    private final ProcessadorFiscal processador;

    @Scheduled(initialDelayString = "${fiscal.worker.intervalo-ms:3000}", fixedDelayString = "${fiscal.worker.intervalo-ms:3000}")
    public void rodar() {
        processador.rodarCiclo();
    }
}
