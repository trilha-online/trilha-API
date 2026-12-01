package online.trilha.api.negocio;

import com.fasterxml.jackson.annotation.JsonInclude;
import online.trilha.api.incorporadora.IncorporadoraTipo;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Um negócio aberto na tela. O que entra depende de quem pergunta e da fase
 * (ver NegocioService.detalhe). Campos ausentes não aparecem no JSON.
 *
 * @param papel               como quem pergunta participa do negócio
 * @param fase                fechamento (antes da trilha começar) ou trilha
 * @param comprador           completo, só o nome ou ausente, conforme papel e fase
 * @param comissao            admin: a divisão inteira; corretor: só a própria linha; vendedor: ausente
 * @param tokenAcompanhamento chave da página pública do comprador (/acompanhar?t=); some quando cancelado
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NegocioDetalheDto(
        UUID id,
        String propostaCodigo,
        NegocioStatus status,
        Fase fase,
        Papel papel,
        OffsetDateTime criadoEm,
        OffsetDateTime jornadaInicio,
        Boolean doSistemaAntigo,
        Cancelamento cancelamento,
        Local local,
        boolean vendaDireta,
        Corretor corretorPrincipal,
        Condicao condicao,
        Comprador comprador,
        List<Comissao> comissao,
        String tokenAcompanhamento
) {

    public enum Fase { fechamento, trilha }

    public enum Papel { admin, vendedor, corretor_principal, corretor }

    public record Cancelamento(String motivo, OffsetDateTime em) { }

    public record Local(UUID incorporadoraId, String incorporadora, IncorporadoraTipo incorporadoraTipo,
                        UUID empreendimentoId, String empreendimento,
                        UUID imovelId, String unidade) { }

    /** parceiroTrilha = corretor independente, sem vínculo com incorporadora. */
    public record Corretor(UUID id, String nome, boolean parceiroTrilha) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Condicao(Integer prazoMeses, BigDecimal valorParcela, BigDecimal valorImovel,
                           BigDecimal valorTabela, boolean condicaoEspecial, String motivoCondicao) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Comprador(String nome, String cpf, String email, String telefone) {

        static Comprador completo(online.trilha.api.comprador.Comprador c) {
            return new Comprador(c.getNome(), c.getCpf(), c.getEmail(), c.getTelefone());
        }

        static Comprador soNome(online.trilha.api.comprador.Comprador c) {
            return new Comprador(c.getNome(), null, null, null);
        }
    }

    public record Comissao(UUID corretorId, String nome, boolean principal, BigDecimal percentual,
                           BigDecimal valorMensal, BigDecimal valorTotal) { }
}
