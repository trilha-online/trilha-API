package online.trilha.api.conta;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Só no perfil dev: cria um admin local quando o banco não tem nenhum, para dar
 * para testar o login pelo Swagger. Em teste e produção esta classe nem existe
 * — lá o admin vem da migração dos dados do Supabase.
 */
@Component
@Profile("dev")
public class AdminLocalDev implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminLocalDev.class);

    private final ContaRepository contas;
    private final PasswordEncoder senhas;
    private final String email;
    private final String senha;

    public AdminLocalDev(ContaRepository contas, PasswordEncoder senhas,
                         @Value("${api.dev.admin.email}") String email,
                         @Value("${api.dev.admin.senha}") String senha) {
        this.contas = contas;
        this.senhas = senhas;
        this.email = email;
        this.senha = senha;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (contas.existeAdmin()) {
            return;
        }
        Conta admin = new Conta();
        admin.setTipo(ContaTipo.trilha_admin);
        admin.setNome("Admin local");
        admin.setEmail(email);
        admin.setSenhaHash(senhas.encode(senha));
        // Como a conta principal de verdade: protegida, para as regras valerem também aqui.
        admin.setProtegido(true);
        contas.save(admin);
        log.info("Admin local criado para testes: {}", email);
    }
}
