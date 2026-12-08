package online.trilha.api.infra.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(securedEnabled = true)
public class SecurityConfig {

    private final FiltroDeToken filtroDeToken;

    public SecurityConfig(FiltroDeToken filtroDeToken) {
        this.filtroDeToken = filtroDeToken;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // API sem sessão: cada requisição se identifica pelo token.
                // Sem sessão não há cookie para roubar, então a proteção CSRF não se aplica.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(autorizar -> autorizar
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/status").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/login").permitAll()
                        // Simulador público: só leitura, forma fixa (ver SimuladorService).
                        .requestMatchers(HttpMethod.GET, "/api/v1/simulador/**").permitAll()
                        // Envio de proposta: o corretor sem login se identifica no formulário (ver EnvioPropostaService).
                        .requestMatchers(HttpMethod.POST, "/api/v1/simulador/propostas").permitAll()
                        // O Asaas não tem sessão: a porta é o token secreto, conferido no controller.
                        .requestMatchers(HttpMethod.POST, "/api/v1/asaas/webhook").permitAll()
                        // Tudo que não foi liberado acima exige login. Rota nova nasce fechada.
                        .anyRequest().authenticated())
                // Sem login: 401 seco, em vez da tela de login do Spring.
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterBefore(filtroDeToken, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // bcrypt é o mesmo formato do Supabase Auth: as senhas atuais vêm junto na migração.
        return new BCryptPasswordEncoder();
    }
}
