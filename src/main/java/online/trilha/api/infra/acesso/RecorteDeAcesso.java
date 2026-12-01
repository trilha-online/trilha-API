package online.trilha.api.infra.acesso;

import online.trilha.api.infra.security.UsuarioLogado;

import java.util.UUID;

/**
 * O "de quem é" de quem está logado — o que no Supabase eram as funções
 * eh_admin_trilha, minha_incorporadora_id, meu_parceiro_id e
 * minha_incorporadora_como_parceiro. Toda consulta que devolve dados de
 * negócio recebe este recorte e filtra por ele.
 *
 * Campo nulo = recorte vazio naquele eixo. Conta desativada, incorporadora
 * desativada ou corretor desativado viram nulo: o login continua, mas não
 * enxerga nada.
 *
 * @param admin                admin da Trilha (enxerga tudo)
 * @param incorporadoraPropria vendedor: a incorporadora cuja conta é a logada, se ativa
 * @param parceiroProprio      corretor: o próprio cadastro de parceiro, se ativo
 * @param incorporadoraVinculo corretor vinculado: a incorporadora dele, se os dois estiverem ativos
 */
public record RecorteDeAcesso(
        UsuarioLogado usuario,
        boolean admin,
        UUID incorporadoraPropria,
        UUID parceiroProprio,
        UUID incorporadoraVinculo
) {
}
