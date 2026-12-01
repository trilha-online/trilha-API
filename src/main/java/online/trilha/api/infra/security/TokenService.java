package online.trilha.api.infra.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import online.trilha.api.conta.Conta;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Emite e confere os tokens de login (JWT assinado com HMAC-SHA256). */
@Service
public class TokenService {

    private static final String EMISSOR = "trilha-api";

    private final Algorithm algoritmo;
    private final Duration validade;

    public TokenService(@Value("${api.seguranca.jwt.segredo}") String segredo,
                        @Value("${api.seguranca.jwt.validade}") Duration validade) {
        this.algoritmo = Algorithm.HMAC256(segredo);
        this.validade = validade;
    }

    public TokenEmitido emitir(Conta conta) {
        Instant agora = Instant.now();
        Instant expiraEm = agora.plus(validade);
        String token = JWT.create()
                .withIssuer(EMISSOR)
                // O sujeito é o id da conta, não o e-mail: trocar o e-mail não derruba nem desvia o login.
                .withSubject(conta.getId().toString())
                .withIssuedAt(agora)
                .withExpiresAt(expiraEm)
                .sign(algoritmo);
        return new TokenEmitido(token, expiraEm);
    }

    /** Vazio quando o token é inválido, adulterado ou vencido. */
    public Optional<TokenConferido> conferir(String token) {
        try {
            DecodedJWT jwt = JWT.require(algoritmo).withIssuer(EMISSOR).build().verify(token);
            return Optional.of(new TokenConferido(UUID.fromString(jwt.getSubject()), jwt.getIssuedAtAsInstant()));
        } catch (JWTVerificationException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record TokenEmitido(String token, Instant expiraEm) {
    }

    public record TokenConferido(UUID contaId, Instant emitidoEm) {
    }
}
