package online.trilha.api.infra.validacao;

/** CPF, CNPJ e telefone brasileiros — as mesmas regras do lib/br.ts do painel. */
public final class Documentos {

    private Documentos() {
    }

    /** Só os dígitos. Nulo vira vazio. */
    public static String digitos(String valor) {
        return valor == null ? "" : valor.replaceAll("\\D", "");
    }

    public static boolean cpfValido(String valor) {
        String cpf = digitos(valor);
        if (cpf.length() != 11 || cpf.chars().distinct().count() == 1) return false;
        return digitoVerificador(cpf, 9, 10) == cpf.charAt(9) - '0'
                && digitoVerificador(cpf, 10, 11) == cpf.charAt(10) - '0';
    }

    public static boolean cnpjValido(String valor) {
        String cnpj = digitos(valor);
        if (cnpj.length() != 14 || cnpj.chars().distinct().count() == 1) return false;
        int[] pesos1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] pesos2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        return digitoCnpj(cnpj, pesos1) == cnpj.charAt(12) - '0' && digitoCnpj(cnpj, pesos2) == cnpj.charAt(13) - '0';
    }

    /** Telefone com DDD: 10 dígitos (fixo) ou 11 (celular). */
    public static boolean telefoneValido(String valor) {
        int n = digitos(valor).length();
        return n == 10 || n == 11;
    }

    /** Só os dígitos, sem o DDI 55 quando ele vem na frente (12 ou 13 dígitos). */
    public static String telefoneNacional(String valor) {
        String d = digitos(valor);
        return (d.length() == 12 || d.length() == 13) && d.startsWith("55") ? d.substring(2) : d;
    }

    private static int digitoVerificador(String cpf, int quantos, int pesoInicial) {
        int soma = 0;
        for (int i = 0; i < quantos; i++) soma += (cpf.charAt(i) - '0') * (pesoInicial - i);
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    private static int digitoCnpj(String cnpj, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < pesos.length; i++) soma += (cnpj.charAt(i) - '0') * pesos[i];
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
