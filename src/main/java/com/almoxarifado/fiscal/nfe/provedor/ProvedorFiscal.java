package com.almoxarifado.fiscal.nfe.provedor;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;

import java.util.List;

/**
 * A API que fala com a SEFAZ. Erros de comunicação saem como {@link FalhaComunicacao} (tenta de novo depois);
 * recusa de evento sai como BusinessException.
 */
public interface ProvedorFiscal {

    String nome();

    AmbienteFiscal ambiente();

    default boolean ativo() {
        return true;
    }

    /** Envia a nota. A resposta costuma ser PROCESSANDO: o resultado vem pela consulta ou pelo webhook. */
    RetornoNfe emitir(DadosNfe dados);

    RetornoNfe consultar(String referencia);

    RetornoEvento cancelar(String referencia, String justificativa);

    RetornoEvento cartaCorrecao(String referencia, String correcao);

    void enviarEmail(String referencia, List<String> emails);

    byte[] baixar(String caminho);

    /** Rede fora, API fora do ar ou resposta inesperada: nada foi decidido, pode tentar de novo. */
    class FalhaComunicacao extends RuntimeException {
        public FalhaComunicacao(String mensagem, Throwable causa) {
            super(mensagem, causa);
        }
    }
}
