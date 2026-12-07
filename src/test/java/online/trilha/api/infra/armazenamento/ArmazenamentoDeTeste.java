package online.trilha.api.infra.armazenamento;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * O armazenamento de mentira dos testes automáticos: no lugar do R2, guarda os
 * arquivos em memória. Assim os testes não dependem da internet nem de chave.
 */
@Component
@Primary
public class ArmazenamentoDeTeste implements Armazenamento {

    private final Map<String, byte[]> objetos = new ConcurrentHashMap<>();

    @Override
    public void guardar(String caminho, byte[] conteudo, String tipoMime) {
        objetos.put(caminho, conteudo);
    }

    @Override
    public String link(String caminho, Duration validade, String nomeParaBaixar) {
        return "https://armazenamento.teste/" + caminho + "?validade=" + validade.toSeconds()
                + (nomeParaBaixar == null ? "" : "&baixar=" + nomeParaBaixar);
    }

    @Override
    public void apagar(String caminho) {
        objetos.remove(caminho);
    }

    public boolean tem(String caminho) {
        return objetos.containsKey(caminho);
    }

    /** Quantos objetos estão guardados sob este prefixo (ex.: negócio/tarefa/). */
    public long quantosEm(String prefixo) {
        return objetos.keySet().stream().filter(c -> c.startsWith(prefixo)).count();
    }
}
