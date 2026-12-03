package com.almoxarifado.shared;

import com.almoxarifado.shared.documento.Documento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentoTest {

    @ParameterizedTest
    @ValueSource(strings = {"11.222.333/0001-81", "11222333000181", "12.ABC.345/01DE-35", "12abc34501de35"})
    void aceitaCnpjNumericoEAlfanumerico(String cnpj) {
        assertThat(Documento.cnpjValido(Documento.normalizar(cnpj))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"11222333000182", "12ABC34501DE36", "00000000000000", "1122233300018", "1122233300018A"})
    void recusaCnpjErrado(String cnpj) {
        assertThat(Documento.cnpjValido(cnpj)).isFalse();
    }

    @Test
    void confereCpf() {
        assertThat(Documento.cpfValido("52998224725")).isTrue();
        assertThat(Documento.cpfValido("52998224724")).isFalse();
        assertThat(Documento.cpfValido("11111111111")).isFalse();
    }

    @Test
    void normalizaEFormata() {
        assertThat(Documento.normalizar(" ./- ")).isNull();
        assertThat(Documento.formatar("11222333000181")).isEqualTo("11.222.333/0001-81");
        assertThat(Documento.formatar("52998224725")).isEqualTo("529.982.247-25");
    }
}
