package online.trilha.api.infra.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Lê o token de cada requisição e identifica quem está chamando. Token ausente
 * ou inválido não derruba a requisição aqui: ela segue sem login, e a rota
 * fechada responde 401 sozinha.
 */
@Component
public class FiltroDeToken extends OncePerRequestFilter {

    private static final String PREFIXO = "Bearer ";

    private final TokenService tokens;
    private final ContaRepository contas;

    public FiltroDeToken(TokenService tokens, ContaRepository contas) {
        this.tokens = tokens;
        this.contas = contas;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        String cabecalho = requisicao.getHeader("Authorization");
        if (cabecalho != null && cabecalho.startsWith(PREFIXO)) {
            tokens.conferir(cabecalho.substring(PREFIXO.length()))
                    // A conta é lida do banco a cada requisição: desativou, o acesso cai na hora,
                    // sem esperar o token vencer.
                    .flatMap(conferido -> contas.findById(conferido.contaId())
                            .filter(conta -> conta.isAtivo())
                            .filter(conta -> emitidoDepoisDaUltimaTrocaDeSenha(conta, conferido.emitidoEm())))
                    .ifPresent(this::autenticar);
        }
        cadeia.doFilter(requisicao, resposta);
    }

    /** Trocou a senha, os logins anteriores deixam de valer (ex.: celular perdido). */
    private boolean emitidoDepoisDaUltimaTrocaDeSenha(Conta conta, Instant emitidoEm) {
        if (conta.getSenhaAlteradaEm() == null) {
            return true;
        }
        // O token guarda o horário em segundos inteiros; a comparação também.
        Instant troca = conta.getSenhaAlteradaEm().toInstant().truncatedTo(ChronoUnit.SECONDS);
        return !emitidoEm.isBefore(troca);
    }

    private void autenticar(Conta conta) {
        var usuario = new UsuarioLogado(conta.getId(), conta.getNome(), conta.getTipo());
        var papel = new SimpleGrantedAuthority("ROLE_" + conta.getTipo().name().toUpperCase());
        var autenticacao = new UsernamePasswordAuthenticationToken(usuario, null, List.of(papel));
        SecurityContextHolder.getContext().setAuthentication(autenticacao);
    }
}
