package online.trilha.api.repasse;

/** Situação do lote de repasse. No banco é texto com check. */
public enum LoteStatus {
    preparado, enviando, enviado, concluido, falhou, verificar
}
