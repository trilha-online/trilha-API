package online.trilha.api.repasse;

import online.trilha.api.comum.ChavePixTipo;
import online.trilha.api.infra.asaas.ClienteAsaas.TipoChave;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** As regras da chave Pix, iguais às do painel (lib/asaas.ts e lib/chave-pix.ts). */
class ChavesPixTest {

    @Test
    void tipoDoCadastroVenceOFormato() {
        assertThat(ChavesPix.tipo("qualquer coisa", ChavePixTipo.email)).isEqualTo(TipoChave.EMAIL);
        assertThat(ChavesPix.tipo("53999990000", ChavePixTipo.telefone)).isEqualTo(TipoChave.PHONE);
    }

    @Test
    void semTipoDeduzPeloFormato() {
        assertThat(ChavesPix.tipo(" Fulano@Trilha.online ", null)).isEqualTo(TipoChave.EMAIL);
        assertThat(ChavesPix.tipo("123e4567-e89b-12d3-a456-426614174000", null)).isEqualTo(TipoChave.EVP);
        assertThat(ChavesPix.tipo("529.982.247-25", null)).isEqualTo(TipoChave.CPF);
        assertThat(ChavesPix.tipo("53999990000", null)).isEqualTo(TipoChave.PHONE); // 11 dígitos, CPF inválido
        assertThat(ChavesPix.tipo("11.222.333/0001-81", null)).isEqualTo(TipoChave.CNPJ);
        assertThat(ChavesPix.tipo("+55 53 99999-0000", null)).isEqualTo(TipoChave.PHONE);
        assertThat(ChavesPix.tipo("5332220000", null)).isEqualTo(TipoChave.PHONE);
        assertThat(ChavesPix.tipo("pix-sem-formato", null)).isNull();
    }

    @Test
    void normalizaNoFormatoDoAsaas() {
        assertThat(ChavesPix.normalizar("529.982.247-25", TipoChave.CPF)).isEqualTo("52998224725");
        assertThat(ChavesPix.normalizar("(53) 99999-0000", TipoChave.PHONE)).isEqualTo("+5553999990000");
        assertThat(ChavesPix.normalizar("+55 53 99999-0000", TipoChave.PHONE)).isEqualTo("+5553999990000");
        assertThat(ChavesPix.normalizar(" Fulano@Trilha.online ", TipoChave.EMAIL)).isEqualTo("fulano@trilha.online");
    }

    @Test
    void mascaraEDizDeQuemEOProblema() {
        assertThat(ChavesPix.mascarar("fulano@trilha.online")).isEqualTo("fu•••@trilha.online");
        assertThat(ChavesPix.mascarar("52998224725")).isEqualTo("•••4725");
        assertThat(ChavesPix.mascarar(" ")).isNull();
        assertThat(ChavesPix.ehProblemaDeChave("Chave Pix não encontrada")).isTrue();
        assertThat(ChavesPix.ehProblemaDeChave("Saldo insuficiente para a transferência Pix")).isFalse();
        assertThat(ChavesPix.ehProblemaDeChave("Erro interno")).isFalse();
    }
}
