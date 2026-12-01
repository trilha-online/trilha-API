package online.trilha.api.conta;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Regras que protegem o acesso administrativo. Cada teste roda numa transação
 * desfeita no fim, para a contagem de admins de um não atrapalhar o outro.
 *
 * Outras classes de teste deixam admins no banco (os cenários de permissão).
 * Antes de cada teste daqui, eles são desativados dentro da transação — que é
 * desfeita no fim — para o "último admin ativo" ser de fato o que o teste criou,
 * não importa a ordem em que as classes rodam.
 */
@Transactional
class ContaServiceIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private ContaService servico;

    @Autowired
    private ContaRepository contas;

    @BeforeEach
    void semOutrosAdminsAtivos() {
        contas.findAll().stream()
                .filter(c -> c.getTipo() == ContaTipo.trilha_admin && c.isAtivo())
                .forEach(c -> c.setAtivo(false));
        contas.flush();
    }

    // ---------------------------------------------------------------- conta protegida

    @Test
    void contaProtegidaNaoPodeSerApagada() {
        Conta principal = admin(true);
        admin(false); // mesmo havendo outro admin

        assertThatThrownBy(() -> servico.excluir(principal.getId()))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessageContaining("não pode ser apagada");
    }

    @Test
    void contaProtegidaNaoPodeSerDesativada() {
        Conta principal = admin(true);
        admin(false);

        assertThatThrownBy(() -> servico.desativar(principal.getId()))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessageContaining("não pode ser desativada");
    }

    @Test
    void contaProtegidaTemDeContinuarAdmin() {
        Conta principal = admin(true);
        admin(false);

        assertThatThrownBy(() -> servico.alterarTipo(principal.getId(), ContaTipo.parceiro))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessageContaining("continuar sendo administradora");
    }

    // ---------------------------------------------------------------- último admin

    @Test
    void ultimoAdminAtivoNaoPodeSerDesativado() {
        Conta unico = admin(false);

        assertThatThrownBy(() -> servico.desativar(unico.getId()))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessageContaining("único administrador ativo");
    }

    @Test
    void ultimoAdminAtivoNaoPodeTrocarDeTipo() {
        Conta unico = admin(false);

        assertThatThrownBy(() -> servico.alterarTipo(unico.getId(), ContaTipo.incorporadora))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessageContaining("único administrador ativo");
    }

    @Test
    void ultimoAdminAtivoNaoPodeSerApagado() {
        Conta unico = admin(false);

        assertThatThrownBy(() -> servico.excluir(unico.getId()))
                .isInstanceOf(RegraDeNegocioException.class)
                .hasMessageContaining("único administrador ativo");
    }

    @Test
    void comOutroAdminAtivoUmPodeSerDesativado() {
        Conta primeiro = admin(false);
        admin(false);

        assertThat(servico.desativar(primeiro.getId()).isAtivo()).isFalse();
    }

    @Test
    void adminDesativadoNaoContaComoAdminAtivo() {
        Conta ativo = admin(false);
        Conta inativo = admin(false);
        inativo.setAtivo(false);

        // O único ativo continua sendo o último, mesmo existindo um admin desativado.
        assertThatThrownBy(() -> servico.desativar(ativo.getId()))
                .isInstanceOf(RegraDeNegocioException.class);
    }

    @Test
    void contaComumPodeSerDesativadaEReativada() {
        Conta corretor = conta(ContaTipo.parceiro, false);

        assertThat(servico.desativar(corretor.getId()).isAtivo()).isFalse();
        assertThat(servico.reativar(corretor.getId()).isAtivo()).isTrue();
    }

    // ---------------------------------------------------------------- apoio

    private Conta admin(boolean protegido) {
        return conta(ContaTipo.trilha_admin, protegido);
    }

    private Conta conta(ContaTipo tipo, boolean protegido) {
        Conta conta = new Conta();
        conta.setTipo(tipo);
        conta.setNome("Teste");
        conta.setEmail("conta-" + UUID.randomUUID() + "@trilha.test");
        conta.setProtegido(protegido);
        return contas.saveAndFlush(conta);
    }
}
