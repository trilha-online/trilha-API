package online.trilha.api.infra.armazenamento;

import java.time.Duration;

/**
 * Onde moram os arquivos do fechamento. Quem usa só conhece o caminho; o
 * provedor (hoje o R2 da Cloudflare) fica atrás desta interface. Nos testes
 * automáticos entra um armazenamento de mentira, em memória.
 */
public interface Armazenamento {

    void guardar(String caminho, byte[] conteudo, String tipoMime);

    /**
     * Um link assinado que vale pouco tempo: o suficiente para o navegador abrir,
     * curto demais para ser repassado.
     *
     * @param nomeParaBaixar nulo = abrir no navegador; preenchido = baixar com este nome
     */
    String link(String caminho, Duration validade, String nomeParaBaixar);

    void apagar(String caminho);
}
