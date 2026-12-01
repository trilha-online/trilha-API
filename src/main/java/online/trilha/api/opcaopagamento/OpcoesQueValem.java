package online.trilha.api.opcaopagamento;

import java.util.List;
import java.util.UUID;

/**
 * De onde vêm as condições de pagamento de um empreendimento — a lib/opcoes.ts
 * do painel. A incorporadora define um padrão que vale para tudo; um
 * empreendimento pode ter as suas próprias, e aí elas substituem o padrão
 * INTEIRO, nunca se misturam com ele. Tudo ou nada: uma lista meio herdada e
 * meio própria seria impossível de explicar ao corretor e de conferir.
 *
 * @param origem empreendimento, incorporadora ou nenhuma (sem opção alguma)
 */
public record OpcoesQueValem(List<OpcaoPagamento> opcoes, Origem origem) {

    public enum Origem { empreendimento, incorporadora, nenhuma }

    /** Escolhe entre as opções da incorporadora (os dois níveis) as que valem para o empreendimento. */
    public static OpcoesQueValem resolver(List<OpcaoPagamento> daIncorporadora, UUID empreendimentoId) {
        List<OpcaoPagamento> proprias = daIncorporadora.stream()
                .filter(o -> o.getEmpreendimento() != null && o.getEmpreendimento().getId().equals(empreendimentoId))
                .sorted((a, b) -> Short.compare(a.getOrdem(), b.getOrdem()))
                .toList();
        if (!proprias.isEmpty()) return new OpcoesQueValem(proprias, Origem.empreendimento);

        List<OpcaoPagamento> padrao = daIncorporadora.stream()
                .filter(o -> o.getEmpreendimento() == null)
                .sorted((a, b) -> Short.compare(a.getOrdem(), b.getOrdem()))
                .toList();
        return new OpcoesQueValem(padrao, padrao.isEmpty() ? Origem.nenhuma : Origem.incorporadora);
    }
}
