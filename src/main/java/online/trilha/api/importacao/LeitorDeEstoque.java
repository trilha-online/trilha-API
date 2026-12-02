package online.trilha.api.importacao;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import online.trilha.api.infra.ia.ClienteDeIa;
import online.trilha.api.infra.ia.IaFalhouException;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Lê a tabela de estoque de uma incorporadora com a IA — o
 * lib/ia/extrair-estoque.ts do painel, com o mesmo prompt.
 *
 * PDF e imagem vão inteiros para a IA (ela lê PDF com texto e PDF escaneado).
 * Planilha e texto viram tabela em texto antes: mais seguro e mais barato,
 * porque nenhum valor precisa ser "lido" de uma imagem.
 */
@Component
public class LeitorDeEstoque {

    public enum Metodo { documento, planilha, texto }

    static final String PROMPT = """
            Você recebeu a tabela de estoque de um empreendimento imobiliário.
            Sua tarefa é extrair as unidades que estão DISPONÍVEIS para venda.

            REGRAS OBRIGATÓRIAS:
            1. Só inclua unidades que tenham um PREÇO em reais. Unidades marcadas como
               VENDIDO, RESERVADO, PERMUTA, INDISPONÍVEL, ou sem preço, devem ser IGNORADAS.
            2. NUNCA deduza nem invente um valor. Se um campo não estiver claramente escrito
               no documento, use null. Campo vazio é melhor que campo errado.
            3. Copie os números exatamente como aparecem, sem arredondar e sem converter.
            4. Não invente unidades que não estão no documento.

            Para cada unidade disponível, extraia:
            - identificacao: número ou nome da unidade, como aparece (ex.: "Ap. 410")
            - tipologia: como está escrito (ex.: "Studio", "1D", "Studio Garden", "2 dorm")
            - valor: preço em reais, apenas números (ex.: 566600.00)
            - num_quartos: número de dormitórios. Studio conta como 1.
            - num_suites, num_banheiros, num_vagas: se houver
            - metros_quadrados: área privativa
            - area_total: área total, quando houver e for diferente da privativa
            - area_garden: área de garden, se houver
            - posicao_solar, numero_matricula, matricula_vaga: se houver
            - observacao: observações daquela linha (ex.: "não aceita dação", "decorado")
            - origem: a linha inteira como aparece no documento, em texto corrido

            Extraia também:
            - empreendimento: o nome do empreendimento
            - endereco: o endereço, se aparecer

            RESPONDA APENAS COM JSON, sem texto antes nem depois, neste formato:
            {"empreendimento":"...","endereco":"...","unidades":[{...}]}""";

    private static final int LIMITE_TEXTO = 200_000;

    private final ClienteDeIa ia;
    private final JsonMapper json = JsonMapper.builder().build();

    public LeitorDeEstoque(ClienteDeIa ia) {
        this.ia = ia;
    }

    /** O que a IA leu. Os campos chegam como vieram (número ou texto); quem usa normaliza. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Leitura(String empreendimento, String endereco, List<UnidadeLida> unidades) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UnidadeLida(
            Object identificacao, Object tipologia, Object valor,
            @JsonProperty("num_quartos") Object numQuartos,
            @JsonProperty("num_suites") Object numSuites,
            @JsonProperty("num_banheiros") Object numBanheiros,
            @JsonProperty("num_vagas") Object numVagas,
            @JsonProperty("metros_quadrados") Object metrosQuadrados,
            @JsonProperty("area_total") Object areaTotal,
            @JsonProperty("area_garden") Object areaGarden,
            @JsonProperty("posicao_solar") Object posicaoSolar,
            @JsonProperty("numero_matricula") Object numeroMatricula,
            @JsonProperty("matricula_vaga") Object matriculaVaga,
            Object observacao, Object origem) {
    }

    /** Decide como o arquivo vai ser lido, pelo nome e pelo tipo. */
    public static Metodo escolherMetodo(String nome, String mime) {
        String ext = nome == null || !nome.contains(".") ? "" : nome.substring(nome.lastIndexOf('.') + 1).toLowerCase();
        if (Set.of("xlsx", "xls", "xlsm").contains(ext)) return Metodo.planilha;
        if (Set.of("csv", "txt", "tsv").contains(ext)) return Metodo.texto;
        // PDF, imagens, Word e o resto vão como documento.
        return Metodo.documento;
    }

    public Leitura ler(byte[] arquivo, String nome, String mime, String contexto, Metodo metodo) {
        String instrucao = contexto == null || contexto.isBlank() ? PROMPT
                : PROMPT + "\n\nCONTEXTO ADICIONAL DE QUEM ENVIOU O ARQUIVO (leve em conta):\n" + contexto.trim();

        List<ClienteDeIa.Parte> partes = new ArrayList<>();
        if (metodo == Metodo.documento) {
            partes.add(new ClienteDeIa.Documento(arquivo, mime == null || mime.isBlank() ? "application/pdf" : mime));
            partes.add(new ClienteDeIa.Texto(instrucao));
        } else {
            String texto = metodo == Metodo.planilha ? planilhaParaTexto(arquivo)
                    : new String(arquivo, StandardCharsets.UTF_8);
            if (texto.length() > LIMITE_TEXTO) texto = texto.substring(0, LIMITE_TEXTO);
            partes.add(new ClienteDeIa.Texto(instrucao + "\n\nCONTEÚDO DO ARQUIVO \"" + nome + "\":\n\n" + texto));
        }

        Leitura leitura = extrairJson(ia.perguntar(partes));
        if (leitura.unidades() == null) {
            throw new IaFalhouException("A IA respondeu num formato inesperado (sem lista de unidades).");
        }
        return leitura;
    }

    /**
     * A resposta vem embrulhada em ```json ... ``` mesmo quando se pede JSON
     * puro. Descasca antes; se ainda assim falhar, tenta do primeiro { ao último }.
     */
    Leitura extrairJson(String texto) {
        String limpo = texto.trim().replaceFirst("(?i)^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "").trim();
        try {
            return json.readValue(limpo, Leitura.class);
        } catch (RuntimeException e) {
            int inicio = limpo.indexOf('{');
            int fim = limpo.lastIndexOf('}');
            if (inicio >= 0 && fim > inicio) {
                try {
                    return json.readValue(limpo.substring(inicio, fim + 1), Leitura.class);
                } catch (RuntimeException ignorada) {
                    // cai na mensagem abaixo
                }
            }
            throw new IaFalhouException("A IA não devolveu um JSON válido.");
        }
    }

    /** Todas as planilhas do arquivo em texto, uma linha por linha, células separadas por " | ". */
    static String planilhaParaTexto(byte[] arquivo) {
        try (Workbook pasta = WorkbookFactory.create(new ByteArrayInputStream(arquivo))) {
            DataFormatter formato = new DataFormatter();
            StringBuilder saida = new StringBuilder();
            for (Sheet planilha : pasta) {
                saida.append("--- planilha: ").append(planilha.getSheetName()).append(" ---\n");
                for (Row linha : planilha) {
                    List<String> celulas = new ArrayList<>();
                    for (int c = 0; c < linha.getLastCellNum(); c++) {
                        Cell celula = linha.getCell(c, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                        celulas.add(celula == null ? "" : formato.formatCellValue(celula).trim());
                    }
                    if (celulas.stream().anyMatch(s -> !s.isEmpty())) {
                        saida.append(String.join(" | ", celulas)).append('\n');
                    }
                }
            }
            return saida.toString();
        } catch (Exception e) {
            throw new IaFalhouException("Não foi possível abrir a planilha. Confira se o arquivo é .xlsx ou .xls válido.");
        }
    }
}
