package online.trilha.api.banco;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.conta.ContaTipo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** O banco não deixa existir dois logins que, para quem digita, são o mesmo e-mail. */
class ContaLoginIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private ContaRepository contas;

    @Test
    void emailDeLoginEUnicoSemDiferenciarMaiusculas() {
        contas.saveAndFlush(novaConta("Login.Unico@trilha.test"));

        assertThatThrownBy(() -> contas.saveAndFlush(novaConta("login.unico@TRILHA.test")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void contaNovaNasceAtivaSemProtecaoESemSenha() {
        Conta salva = contas.saveAndFlush(novaConta("nova.conta@trilha.test"));

        assertThat(salva.getId()).isNotNull();
        assertThat(salva.isAtivo()).isTrue();
        assertThat(salva.isProtegido()).isFalse();
        assertThat(salva.getSenhaHash()).isNull();
    }

    private Conta novaConta(String email) {
        Conta conta = new Conta();
        conta.setTipo(ContaTipo.parceiro);
        conta.setNome("Teste");
        conta.setEmail(email);
        return conta;
    }
}
