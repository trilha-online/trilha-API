package online.trilha.api.banco;

import online.trilha.api.BaseIntegracaoTest;
import online.trilha.api.configfinanceiro.AsaasAmbiente;
import online.trilha.api.configfinanceiro.ConfigFinanceiro;
import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** O banco que o Flyway monta do zero é o banco que a API espera. */
class BancoIntegracaoTest extends BaseIntegracaoTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ConfigFinanceiroRepository configFinanceiro;

    @Test
    void todasAsMigracoesRodaramSemFalha() {
        Integer falhas = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where not success", Integer.class);

        assertThat(falhas).isZero();
    }

    @Test
    void configuracaoFinanceiraNasceSeguraComJanelaDeRepasse13a14() {
        ConfigFinanceiro config = configFinanceiro.findById(ConfigFinanceiro.ID_UNICO).orElseThrow();

        assertThat(config.getAsaasAmbiente()).isEqualTo(AsaasAmbiente.sandbox);
        assertThat(config.isCobrancaLigada()).isFalse();
        assertThat(config.isRepasseLigado()).isFalse();
        assertThat(config.getDiaRepasseInicio()).isEqualTo(13);
        assertThat(config.getDiaRepasseFim()).isEqualTo(14);
    }
}
