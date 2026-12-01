package online.trilha.api.repasse;

/** Espelha o enum repasse_status do banco. */
public enum RepasseStatus {
    aguardando_pagamento, pronto, enviado, concluido, falhou, cancelado
}
