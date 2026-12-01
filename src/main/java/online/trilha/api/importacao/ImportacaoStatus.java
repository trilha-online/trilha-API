package online.trilha.api.importacao;

/** Espelha o enum importacao_status do banco (minúsculas de propósito, ver ChavePixTipo). */
public enum ImportacaoStatus {
    processando, aguardando_revisao, aplicada, descartada, erro
}
