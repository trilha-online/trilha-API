package online.trilha.api.chavepix;

import online.trilha.api.aviso.Aviso;
import online.trilha.api.aviso.AvisoGravidade;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraRepository;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parceiro.ParceiroRepository;
import online.trilha.api.parcela.Vencimentos;
import online.trilha.api.repasse.ChavesPix;
import online.trilha.api.repasse.MontagemDeLotes;
import online.trilha.api.repasse.RepasseBeneficiario;
import online.trilha.api.repasse.RepasseLote;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.NumberFormat;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Tudo o que se avisa sobre uma chave Pix.
 *
 * TROCA DE CHAVE. No painel, um gatilho no banco (incorporadora_troca_chave_pix,
 * parceiro_troca_chave_pix, ficha_vendedor_troca_chave_pix → registrar_troca_chave_pix)
 * registrava toda troca em chave_pix_alteracao e avisava a Trilha; depois, o
 * lib/chave-pix.ts avisava o dono. Aqui não há gatilho (quem carimba é a API):
 * TODA escrita que muda uma chave chama {@link #seMudou}, na mesma transação.
 * Hoje: a ficha do vendedor (e o cadastro do proprietário PF que ela atualiza).
 * No Sprint 6b: os cadastros de incorporadora, proprietário e corretor.
 *
 * O dono é avisado na hora, no sino dele, e a troca fica marcada como avisada.
 * A ficha do PF e o cadastro dele mudam juntos e geram duas linhas de
 * histórico, mas UM aviso para a Trilha e UM para o dono (mesma chave do
 * aviso: mesmo dono, mesmo antes → depois, mesmo dia), como no painel.
 * O WhatsApp ao dono entra no Sprint 7.
 *
 * REPASSE QUE A CHAVE DERRUBOU. Quando o Pix não sai por causa da chave, o
 * dono é avisado (avisarDonoDoRepasse do painel). Um aviso por lote.
 *
 * Sem transação própria: roda na de quem chamou.
 */
@Component
public class AvisosDeChavePix {

    private static final DateTimeFormatter QUANDO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    /** Por que o repasse não saiu: o texto ao dono muda. */
    public enum MotivoRecusa { sem_chave, formato, recusada }

    private final ChavePixAlteracaoRepository alteracoes;
    private final AvisoRepository avisos;
    private final ContaRepository contas;
    private final IncorporadoraRepository incorporadoras;
    private final ParceiroRepository parceiros;
    private final MontagemDeLotes montagem;

    public AvisosDeChavePix(ChavePixAlteracaoRepository alteracoes, AvisoRepository avisos, ContaRepository contas,
                            IncorporadoraRepository incorporadoras, ParceiroRepository parceiros,
                            MontagemDeLotes montagem) {
        this.alteracoes = alteracoes;
        this.avisos = avisos;
        this.contas = contas;
        this.incorporadoras = incorporadoras;
        this.parceiros = parceiros;
        this.montagem = montagem;
    }

    /** chave_pix_normalizada do banco: sem os espaços das pontas; vazia = sem chave. */
    public static String normalizada(String chave) {
        if (chave == null) return null;
        String t = chave.replaceAll("^ +| +$", "");
        return t.isEmpty() ? null : t;
    }

    /**
     * Registra a troca se a chave (ou o tipo) mudou de fato. As chaves chegam
     * cruas: a comparação é com elas normalizadas, como nos gatilhos do painel.
     *
     * @param negocio só na troca que veio da ficha do vendedor
     * @param quem    a conta que salvou; nula = feita pelo sistema
     */
    public void seMudou(ChavePixDono donoTipo, UUID donoId, ChavePixOrigem origem, Negocio negocio,
                        String antiga, String nova, String tipoAntigo, String tipoNovo, UUID quem) {
        String a = normalizada(antiga);
        String n = normalizada(nova);
        if (Objects.equals(a, n) && Objects.equals(tipoAntigo, tipoNovo)) return;
        registrar(donoTipo, donoId, origem, negocio, a, n, tipoAntigo, tipoNovo, quem);
    }

    // ------------------------------------------------------------ troca de chave

    private record Dono(String nomeCadastro, String linkTrilha, String caminhoDono, UUID contaId,
                        Incorporadora incorporadora, Parceiro parceiro) {
    }

    private void registrar(ChavePixDono donoTipo, UUID donoId, ChavePixOrigem origem, Negocio negocio,
                           String antiga, String nova, String tipoAntigo, String tipoNovo, UUID quemId) {
        Conta quem = quemId == null ? null : contas.findById(quemId).orElse(null);
        PapelAlteracao papel = quem == null ? PapelAlteracao.sistema : switch (quem.getTipo()) {
            case trilha_admin -> PapelAlteracao.trilha;
            case incorporadora -> PapelAlteracao.incorporadora;
            case parceiro -> PapelAlteracao.parceiro;
        };
        Dono dono = lerDono(donoTipo, donoId);
        ZonedDateTime agora = ZonedDateTime.now(Vencimentos.BRASILIA);
        String dia = agora.toLocalDate().toString();

        ChavePixAlteracao alt = new ChavePixAlteracao();
        alt.setDonoTipo(donoTipo);
        alt.setIncorporadora(donoTipo == ChavePixDono.incorporadora ? incorporadoras.getReferenceById(donoId) : null);
        alt.setParceiro(donoTipo == ChavePixDono.parceiro ? parceiros.getReferenceById(donoId) : null);
        alt.setOrigem(origem);
        alt.setNegocio(negocio);
        alt.setChaveAntiga(antiga);
        alt.setChaveNova(nova);
        alt.setTipoAntigo(tipoAntigo);
        alt.setTipoNovo(tipoNovo);
        alt.setAlteradoPor(quem);
        alt.setAlteradoPorPapel(papel);
        alt.setDonoAvisadoEm(OffsetDateTime.now());
        alteracoes.save(alt);

        // ----------------------------------------- o sino da Trilha (registrar_troca_chave_pix)
        String chaveTrilha = "pix:" + donoTipo + ":" + donoId + ":" + md5(nz(antiga) + ">" + nz(nova)) + ":" + dia;
        if (!avisos.existsByChave(chaveTrilha)) {
            Aviso a = new Aviso();
            a.setChave(chaveTrilha);
            a.setTipo("chave_pix");
            // Troca feita pela própria Trilha é informação; feita por outro, atenção.
            a.setGravidade(papel == PapelAlteracao.trilha ? AvisoGravidade.info : AvisoGravidade.atencao);
            a.setTitulo("Chave Pix alterada: " + (dono == null || dono.nomeCadastro() == null
                    ? "cadastro sem nome" : dono.nomeCadastro()));
            a.setTexto("De " + descrever(antiga, tipoAntigo) + " para " + descrever(nova, tipoNovo) + "."
                    + "\nAlterada " + (quem == null || quem.getNome() == null ? "fora do painel"
                    : "por " + quem.getNome() + " (" + rotulo(papel, quem) + ")") + " em " + agora.format(QUANDO) + "."
                    + "\nConfira antes do próximo repasse.");
            a.setLink(dono == null ? null : dono.linkTrilha());
            avisos.save(a);
        }

        // --------------------------------------- o sino do dono (avisarTrocasDeChave)
        if (dono == null) return;
        String chaveDono = "pix-dono:" + hash(donoTipo + ":" + donoId + ":" + nz(antiga) + ">" + nz(nova) + ":" + dia);
        if (avisos.existsByChave(chaveDono)) return;
        boolean propria = quem != null && quem.getId().equals(dono.contaId());
        String mascarada = ChavesPix.mascarar(nova);
        Aviso a = new Aviso();
        a.setChave(chaveDono);
        a.setTipo("chave_pix");
        a.setGravidade(propria ? AvisoGravidade.info : AvisoGravidade.atencao);
        a.setTitulo(propria ? "Sua chave Pix foi alterada" : "Sua chave Pix foi alterada por " + quemTrocou(papel, quem));
        a.setTexto("Em " + agora.format(QUANDO) + ". "
                + (mascarada != null ? "Nova chave: " + mascarada + "." : "A chave foi removida: sem ela, os repasses não saem.")
                + " Se não foi você quem pediu, fale com a equipe da Trilha.");
        a.setLink(dono.caminhoDono());
        a.setIncorporadora(dono.incorporadora());
        a.setParceiro(dono.parceiro());
        avisos.save(a);
    }

    private Dono lerDono(ChavePixDono tipo, UUID id) {
        if (tipo == ChavePixDono.parceiro) {
            return parceiros.findById(id).map(p -> new Dono(p.getNome(), "/parceiros/" + p.getId(), null,
                    p.getConta() == null ? null : p.getConta().getId(), null, p)).orElse(null);
        }
        return incorporadoras.findById(id).map(i -> new Dono(i.getNome(),
                (i.getTipo() == IncorporadoraTipo.proprietario_pf ? "/proprietarios/" : "/incorporadoras/") + i.getId(),
                i.getConta() == null ? null : "/perfil",
                i.getConta() == null ? null : i.getConta().getId(), i, null)).orElse(null);
    }

    /** Como o papel aparece no texto da Trilha: o proprietário PF tem conta do tipo incorporadora. */
    private String rotulo(PapelAlteracao papel, Conta quem) {
        if (papel == PapelAlteracao.incorporadora && incorporadoras.temProprietarioPf(quem.getId())) return "proprietário";
        if (papel == PapelAlteracao.parceiro) return "corretor";
        return papel.name();
    }

    /** Como o dono lê quem trocou (descreverQuem do painel). */
    private static String quemTrocou(PapelAlteracao papel, Conta quem) {
        if (papel == PapelAlteracao.trilha || papel == PapelAlteracao.sistema || quem == null) return "a equipe da Trilha";
        String rotulo = papel == PapelAlteracao.parceiro ? "corretor" : "incorporadora";
        return quem.getNome() != null ? quem.getNome() + " (" + rotulo + ")" : "a " + rotulo;
    }

    private static String descrever(String chave, String tipo) {
        return chave == null ? "sem chave" : chave + (tipo == null ? "" : " (" + tipo + ")");
    }

    // ------------------------------------------------- repasse que a chave derrubou

    /** O aviso no sino do dono da chave de um lote que não saiu por causa dela. Um por lote. */
    public void repasseRecusado(RepasseLote l, MotivoRecusa motivo) {
        String chaveAviso = "pix-recusada-dono:" + l.getId();
        if (avisos.existsByChave(chaveAviso)) return;
        String valor = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(l.getValor());
        Aviso a = new Aviso();
        a.setChave(chaveAviso);
        a.setTipo("repasse");
        a.setGravidade(AvisoGravidade.problema);
        a.setTitulo("Repasse de " + valor + " não enviado: confira sua chave Pix");
        if (motivo == MotivoRecusa.sem_chave) {
            a.setTexto("Não há chave Pix cadastrada. Cadastre e fale com a equipe da Trilha para enviarmos de novo.");
        } else {
            // A chave que o repasse tentou usar é a de AGORA no cadastro.
            String mascarada = ChavesPix.mascarar(montagem.chaveDo(l).chave());
            a.setTexto("A chave cadastrada (" + (mascarada == null ? "—" : mascarada)
                    + ") não funcionou. Corrija e fale com a equipe da Trilha para enviarmos de novo.");
        }
        if (l.getBeneficiario() == RepasseBeneficiario.corretor) {
            if (l.getParceiro() == null) return;
            a.setParceiro(l.getParceiro());
        } else {
            if (l.getIncorporadora() == null) return;
            a.setIncorporadora(l.getIncorporadora());
            // Sem acesso ao painel, não há tela para onde mandar.
            if (l.getIncorporadora().getConta() != null) a.setLink("/perfil");
        }
        avisos.save(a);
    }

    // ------------------------------------------------------------------ apoio

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    static String md5(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** O hash curto do painel (djb2 em base 36): a chave do aviso não carrega a chave Pix em claro. */
    static String hash(String texto) {
        int h = 5381;
        for (int i = 0; i < texto.length(); i++) h = (h << 5) + h + texto.charAt(i);
        return Long.toString(Integer.toUnsignedLong(h), 36);
    }
}
