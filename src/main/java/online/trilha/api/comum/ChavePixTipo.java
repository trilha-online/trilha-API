package online.trilha.api.comum;

/**
 * Espelha o enum chave_pix_tipo do banco. As constantes ficam em minúsculas
 * de propósito: o JPA grava o nome da constante, e ele precisa ser igual ao valor do banco.
 */
public enum ChavePixTipo {
    cpf, cnpj, email, telefone, aleatoria
}
