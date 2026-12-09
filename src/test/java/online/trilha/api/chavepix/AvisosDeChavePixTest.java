package online.trilha.api.chavepix;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Os pedaços que precisam dar o mesmo resultado que no painel. */
class AvisosDeChavePixTest {

    @Test
    void oHashCurtoEIgualAoDoPainel() {
        // Valores calculados com a função do painel (lib/chave-pix.ts), no Node.
        assertThat(AvisosDeChavePix.hash("incorporadora:abc:antiga@pix.test>nova@pix.test:2026-12-09")).isEqualTo("1l3npog");
        assertThat(AvisosDeChavePix.hash("ção é ∑")).isEqualTo("14s90oo");
    }

    @Test
    void normalizaComoOBanco() {
        assertThat(AvisosDeChavePix.normalizada("  chave@pix.test ")).isEqualTo("chave@pix.test");
        assertThat(AvisosDeChavePix.normalizada("   ")).isNull();
        assertThat(AvisosDeChavePix.normalizada(null)).isNull();
        assertThat(AvisosDeChavePix.md5("a>b")).hasSize(32);
    }
}
