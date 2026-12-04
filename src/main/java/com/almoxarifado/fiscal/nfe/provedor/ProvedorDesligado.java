package com.almoxarifado.fiscal.nfe.provedor;

import com.almoxarifado.fiscal.nfe.entity.AmbienteFiscal;
import com.almoxarifado.shared.exception.BusinessException;

import java.util.List;

/** Sem API configurada: a emissão fica desligada e o resto do sistema segue normal. */
public class ProvedorDesligado implements ProvedorFiscal {

    private static BusinessException desligado() {
        return new BusinessException("A emissão de NF-e não está configurada. Veja FISCAL_PROVEDOR no .env.");
    }

    public String nome() { return "desligado"; }
    public AmbienteFiscal ambiente() { return AmbienteFiscal.HOMOLOGACAO; }
    public boolean ativo() { return false; }
    public RetornoNfe emitir(DadosNfe dados) { throw desligado(); }
    public RetornoNfe consultar(String referencia) { throw desligado(); }
    public RetornoEvento cancelar(String referencia, String justificativa) { throw desligado(); }
    public RetornoEvento cartaCorrecao(String referencia, String correcao) { throw desligado(); }
    public void enviarEmail(String referencia, List<String> emails) { throw desligado(); }
    public byte[] baixar(String caminho) { throw desligado(); }
}
