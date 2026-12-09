package online.trilha.api.repasse;

import online.trilha.api.comum.ChavePixTipo;
import online.trilha.api.infra.asaas.ClienteAsaas.TipoChave;
import online.trilha.api.infra.validacao.Documentos;

import java.util.Locale;
import java.util.regex.Pattern;

/** As regras da chave Pix — tipoDaChave, normalizarChave, mascararChave e ehProblemaDeChave do painel. */
public final class ChavesPix {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern ALEATORIA =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SALDO = Pattern.compile("saldo|balance|limite|limit", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHAVE = Pattern.compile("chave|pix|dict|key|destinat", Pattern.CASE_INSENSITIVE);

    private ChavesPix() {
    }

    /**
     * O tipo da chave no formato do Asaas. Quando o cadastro não guarda o tipo
     * (a ficha do proprietário PF não guarda), deduz pelo formato. Na dúvida —
     * 11 dígitos podem ser CPF ou celular —, o dígito verificador decide: CPF
     * válido é CPF; senão, telefone. Nulo = formato que não dá para reconhecer.
     */
    public static TipoChave tipo(String chave, ChavePixTipo doCadastro) {
        if (doCadastro != null) {
            return switch (doCadastro) {
                case cpf -> TipoChave.CPF;
                case cnpj -> TipoChave.CNPJ;
                case email -> TipoChave.EMAIL;
                case telefone -> TipoChave.PHONE;
                case aleatoria -> TipoChave.EVP;
            };
        }
        String c = chave.trim();
        if (EMAIL.matcher(c).matches()) return TipoChave.EMAIL;
        if (ALEATORIA.matcher(c).matches()) return TipoChave.EVP;
        String d = Documentos.digitos(c);
        if (c.startsWith("+")) return TipoChave.PHONE;
        if (d.length() == 14) return TipoChave.CNPJ;
        if (d.length() == 11) return Documentos.cpfValido(d) ? TipoChave.CPF : TipoChave.PHONE;
        if (d.length() == 10 || d.length() == 13) return TipoChave.PHONE;
        return null;
    }

    /** A chave no formato que o Asaas espera para cada tipo. */
    public static String normalizar(String chave, TipoChave tipo) {
        String c = chave.trim();
        return switch (tipo) {
            case CPF, CNPJ -> Documentos.digitos(c);
            case PHONE -> {
                String d = Documentos.digitos(c);
                yield d.length() == 13 && d.startsWith("55") ? "+" + d : "+55" + d;
            }
            case EMAIL -> c.toLowerCase(Locale.ROOT);
            case EVP -> c;
        };
    }

    /** Para mostrar a chave sem expô-la inteira. */
    public static String mascarar(String chave) {
        if (chave == null || chave.isBlank()) return null;
        String c = chave.trim();
        int arroba = c.indexOf('@');
        if (arroba > 0) return c.substring(0, Math.min(2, arroba)) + "•••" + c.substring(arroba);
        if (c.length() <= 4) return "••••";
        return "•••" + c.substring(c.length() - 4);
    }

    /**
     * A recusa é problema DE CHAVE (o dono resolve) ou da Trilha (saldo, limite)?
     * Na dúvida, não: avisar o dono de um problema que não é dele assusta e não resolve nada.
     */
    public static boolean ehProblemaDeChave(String mensagem) {
        String m = mensagem == null ? "" : mensagem;
        if (SALDO.matcher(m).find()) return false;
        return CHAVE.matcher(m).find();
    }
}
