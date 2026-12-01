package online.trilha.api.autenticacao;

import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.infra.exception.CredenciaisInvalidasException;
import online.trilha.api.infra.security.TokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class AutenticacaoService {

    private final ContaRepository contas;
    private final PasswordEncoder senhas;
    private final TokenService tokens;

    /**
     * Hash usado quando o e-mail não existe: a conferência de senha roda do mesmo
     * jeito, e o tempo de resposta não denuncia se o e-mail está cadastrado.
     */
    private final String hashFicticio;

    public AutenticacaoService(ContaRepository contas, PasswordEncoder senhas, TokenService tokens) {
        this.contas = contas;
        this.senhas = senhas;
        this.tokens = tokens;
        this.hashFicticio = senhas.encode("senha-ficticia-so-para-igualar-o-tempo");
    }

    public TokenDto entrar(LoginDto dados) {
        Optional<Conta> encontrada = contas.buscarPorEmailDeLogin(dados.email().trim());

        String hash = encontrada.map(c -> c.getSenhaHash()).orElse(null);
        boolean senhaConfere = senhas.matches(dados.senha(), hash != null ? hash : hashFicticio) && hash != null;

        // Uma resposta só para todos os motivos de recusa.
        Conta conta = encontrada
                .filter(c -> senhaConfere)
                .filter(c -> c.isAtivo())
                .orElseThrow(CredenciaisInvalidasException::new);

        var emitido = tokens.emitir(conta);
        return new TokenDto(emitido.token(), "Bearer", emitido.expiraEm(),
                new TokenDto.ContaResumo(conta.getId(), conta.getNome(), conta.getTipo()));
    }
}
