package online.trilha.api.mensagem;

/** Situação na fila de envio. No banco é texto com check. */
public enum MensagemStatus {
    pendente, enviando, enviada, falhou
}
