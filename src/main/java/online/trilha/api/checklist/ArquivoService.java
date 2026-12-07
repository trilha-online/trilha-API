package online.trilha.api.checklist;

import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.armazenamento.Armazenamento;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Os anexos do fechamento — o armazenamento.ts, o arquivos.ts e a rota
 * /arquivos/[id] do painel, mais as regras do banco: pode_escrever_arquivo_tarefa,
 * pode_ler_arquivo_tarefa, caminho_confere, arquivo_define_pessoa e
 * arquivo_move_documento.
 *
 * Diferença de desenho em relação ao painel: lá o arquivo subia do navegador
 * direto para o Storage (a Vercel corta em 4,5 MB) e a tabela era gravada depois.
 * Aqui o arquivo passa pela API: a permissão é conferida ANTES de guardar, o
 * caminho é montado aqui (ninguém manda caminho), e se a gravação falha o
 * objeto é apagado — não sobra órfão. A compressão das fotos continua sendo do
 * navegador, como no painel.
 *
 * Quem anexa e remove: a Trilha em qualquer tarefa; o vendedor nas da
 * incorporadora; o corretor principal nas do corretor, só no fechamento. Só em
 * tarefa de documento ou de veredito, nunca dispensada, nunca em negócio cancelado.
 *
 * Quem abre: Fechamento.podeAbrirArquivos. Quem não pode abrir recebe 404, o
 * mesmo de "não existe", para não confirmar a existência de um documento alheio.
 */
@Service
@Transactional
public class ArquivoService {

    private static final Logger LOG = LoggerFactory.getLogger(ArquivoService.class);

    /** O teto do bucket do painel. Acima disso o navegador já devia ter comprimido ou dividido. */
    static final long TAMANHO_MAXIMO = 10L * 1024 * 1024;
    static final Duration VALIDADE_DO_LINK = Duration.ofSeconds(60);

    private static final Set<String> TIPOS_ACEITOS = Set.of(
            "application/pdf", "image/jpeg", "image/png", "image/webp", "image/heic", "image/heif");
    private static final Map<String, String> POR_EXTENSAO = Map.of(
            "pdf", "application/pdf", "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png",
            "webp", "image/webp", "heic", "image/heic", "heif", "image/heif");

    private final NegocioService negocios;
    private final NegocioRepository negocioRepo;
    private final ChecklistItemRepository tarefas;
    private final ChecklistArquivoRepository arquivos;
    private final AndamentoDoFechamento andamento;
    private final Armazenamento armazenamento;
    private final ContaRepository contas;

    public ArquivoService(NegocioService negocios, NegocioRepository negocioRepo, ChecklistItemRepository tarefas,
                          ChecklistArquivoRepository arquivos, AndamentoDoFechamento andamento,
                          Armazenamento armazenamento, ContaRepository contas) {
        this.negocios = negocios;
        this.negocioRepo = negocioRepo;
        this.tarefas = tarefas;
        this.arquivos = arquivos;
        this.andamento = andamento;
        this.armazenamento = armazenamento;
        this.contas = contas;
    }

    public record Link(String url, OffsetDateTime expiraEm) {
    }

    /** Anexar. Num documento pendente, o primeiro arquivo conclui a tarefa. Devolve o id do negócio. */
    public UUID enviar(RecorteDeAcesso recorte, UUID negocioId, UUID tarefaId, MultipartFile arquivo,
                       ArquivoPessoa pessoa) {
        String nome = arquivo.getOriginalFilename() == null || arquivo.getOriginalFilename().isBlank()
                ? "arquivo" : arquivo.getOriginalFilename();
        String tipo = tipoDoArquivo(nome, arquivo.getContentType());
        if (tipo == null) throw new RegraDeNegocioException("\"" + nome + "\" não é PDF nem imagem.");
        if (arquivo.isEmpty()) throw new RegraDeNegocioException("\"" + nome + "\" está vazio.");
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new RegraDeNegocioException("\"" + nome + "\" passa de 10 MB. Reduza ou divida o arquivo.");
        }

        negocioRepo.travar(negocioId);
        Negocio n = negocios.visivel(recorte, negocioId);
        ChecklistItem t = tarefas.findById(tarefaId)
                .filter(x -> x.getNegocio().getId().equals(negocioId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Tarefa não encontrada."));
        exigirEscrita(recorte, n, t);

        byte[] conteudo;
        try {
            conteudo = arquivo.getBytes();
        } catch (IOException e) {
            throw new RegraDeNegocioException("Não consegui ler \"" + nome + "\". Tente de novo.");
        }

        String caminho = negocioId + "/" + tarefaId + "/" + UUID.randomUUID().toString().substring(0, 8)
                + "-" + nomeParaCaminho(nome);
        armazenamento.guardar(caminho, conteudo, tipo);
        // Se a gravação abaixo (ou qualquer coisa até o commit) falhar, o objeto sai.
        aoDesfazer(() -> armazenamento.apagar(caminho));

        Conta quem = contas.getReferenceById(recorte.usuario().id());
        ChecklistArquivo a = new ChecklistArquivo();
        a.setChecklistItem(t);
        a.setNegocio(n);
        a.setCaminho(caminho);
        a.setNomeOriginal(nome.length() > 200 ? nome.substring(0, 200) : nome);
        a.setTipoMime(tipo);
        a.setTamanhoBytes(arquivo.getSize());
        a.setPessoa(pessoaDaTarefa(t, pessoa));
        a.setEnviadoPor(quem);
        arquivos.saveAndFlush(a);

        // arquivo_move_documento, na chegada.
        if (t.getTipo() == ChecklistTipo.documento && t.getStatus() == ChecklistStatus.pendente) {
            t.setStatus(ChecklistStatus.concluido);
            t.setConcluidoPor(quem);
            t.setConcluidoEm(OffsetDateTime.now());
            if (t.isExigeValidade() && t.getValidoAte() == null) t.setValidoAte(LocalDate.now().plusDays(30));
        }
        andamento.seguir(n);
        return negocioId;
    }

    /** Remover. A linha sai agora; o objeto, depois do commit. Sem arquivo, o documento volta a pendente. */
    public UUID remover(RecorteDeAcesso recorte, UUID arquivoId) {
        ChecklistArquivo a = arquivoVisivel(recorte, arquivoId, true);
        Negocio n = a.getNegocio();
        ChecklistItem t = a.getChecklistItem();
        exigirEscrita(recorte, n, t);

        String caminho = a.getCaminho();
        arquivos.delete(a);
        arquivos.flush();
        aoConfirmar(() -> armazenamento.apagar(caminho));

        // arquivo_move_documento, na saída do último.
        if (t.getTipo() == ChecklistTipo.documento && t.getStatus() == ChecklistStatus.concluido
                && !arquivos.existsByChecklistItem_Id(t.getId())) {
            t.setStatus(ChecklistStatus.pendente);
            t.setConcluidoPor(null);
            t.setConcluidoEm(null);
            t.setValidoAte(null);
            t.setEmitidoEm(null);
        }
        andamento.seguir(n);
        return n.getId();
    }

    /** Foi anexado como do comprador e é do cônjuge: troca só a marcação. */
    public UUID marcarPessoa(RecorteDeAcesso recorte, UUID arquivoId, ArquivoPessoa pessoa) {
        ChecklistArquivo a = arquivoVisivel(recorte, arquivoId, true);
        exigirEscrita(recorte, a.getNegocio(), a.getChecklistItem());
        a.setPessoa(pessoaDaTarefa(a.getChecklistItem(), pessoa));
        return a.getNegocio().getId();
    }

    /** O link que abre (ou baixa) o arquivo, conferindo a permissão a cada pedido. */
    @Transactional(readOnly = true)
    public Link link(RecorteDeAcesso recorte, UUID arquivoId, boolean baixar) {
        ChecklistArquivo a = arquivoVisivel(recorte, arquivoId, false);
        String url = armazenamento.link(a.getCaminho(), VALIDADE_DO_LINK, baixar ? a.getNomeOriginal() : null);
        return new Link(url, OffsetDateTime.now().plus(VALIDADE_DO_LINK));
    }

    // ------------------------------------------------------------------ regras

    /** O arquivo, se quem pede pode ABRIR os arquivos daquela tarefa. Senão, 404. */
    private ChecklistArquivo arquivoVisivel(RecorteDeAcesso recorte, UUID arquivoId, boolean travar) {
        RecursoNaoEncontradoException naoAchei =
                new RecursoNaoEncontradoException("Arquivo não encontrado ou sem permissão para abrir.");
        ChecklistArquivo a = arquivos.findById(arquivoId).orElseThrow(() -> naoAchei);
        UUID negocioId = a.getNegocio().getId();
        if (travar) negocioRepo.travar(negocioId);
        Negocio n;
        try {
            n = negocios.visivel(recorte, negocioId);
        } catch (RecursoNaoEncontradoException e) {
            throw naoAchei;
        }
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, n);
        if (!Fechamento.podeAbrirArquivos(a.getChecklistItem(), papel, NegocioService.fase(n))) throw naoAchei;
        return a;
    }

    /** pode_escrever_arquivo_tarefa, com a regra de 01/dez: na trilha o corretor só lê. */
    private static void exigirEscrita(RecorteDeAcesso recorte, Negocio n, ChecklistItem t) {
        boolean pode = switch (PapelNoNegocio.de(recorte, n)) {
            case admin -> true;
            case vendedor -> t.getAtor() == ChecklistAtor.incorporadora;
            case corretor_principal -> t.getAtor() == ChecklistAtor.parceiro
                    && NegocioService.fase(n) == NegocioDetalheDto.Fase.fechamento;
            case corretor -> false;
        };
        if (!pode) throw new SemPermissaoException("Você não pode anexar nem remover arquivos nesta tarefa.");
        if (n.getStatus() == NegocioStatus.cancelado) {
            throw new RegraDeNegocioException("Este negócio foi cancelado: os arquivos não mudam mais.");
        }
        if (t.getTipo() != ChecklistTipo.documento && t.getTipo() != ChecklistTipo.veredito) {
            throw new RegraDeNegocioException("Esta tarefa não recebe arquivos.");
        }
        if (t.getStatus() == ChecklistStatus.nao_se_aplica) {
            throw new RegraDeNegocioException("Esta tarefa foi dispensada. Desfaça a dispensa antes.");
        }
    }

    /** arquivo_define_pessoa: de quem é o documento só existe nas tarefas do comprador e do vendedor. */
    static ArquivoPessoa pessoaDaTarefa(ChecklistItem t, ArquivoPessoa pedida) {
        if (t.getAtor() == ChecklistAtor.parceiro) {
            return pedida == ArquivoPessoa.conjuge ? ArquivoPessoa.conjuge : ArquivoPessoa.comprador;
        }
        if (Fechamento.ETAPA_VENDEDOR.equals(t.getEtapa())) {
            return pedida == ArquivoPessoa.conjuge ? ArquivoPessoa.conjuge : ArquivoPessoa.vendedor;
        }
        return null;
    }

    /** O tipo pelo que veio no envio ou, na falta, pela extensão (o Windows não informa o HEIC). */
    static String tipoDoArquivo(String nome, String informado) {
        String tipo = informado == null ? "" : informado.toLowerCase(Locale.ROOT);
        if (TIPOS_ACEITOS.contains(tipo)) return tipo;
        int ponto = nome.lastIndexOf('.');
        return ponto < 0 ? null : POR_EXTENSAO.get(nome.substring(ponto + 1).toLowerCase(Locale.ROOT));
    }

    /** Nome legível e seguro para o caminho. O nome original, com acento e espaço, fica na tabela. */
    static String nomeParaCaminho(String nome) {
        String limpo = Normalizer.normalize(nome, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-zA-Z0-9._-]+", "-")
                .replaceAll("-+", "-")
                .replaceAll("^-|-$", "");
        if (limpo.isEmpty()) limpo = "arquivo";
        return limpo.length() > 80 ? limpo.substring(limpo.length() - 80) : limpo;
    }

    private static void aoDesfazer(Runnable acao) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) executarSemDerrubar(acao);
            }
        });
    }

    private static void aoConfirmar(Runnable acao) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                executarSemDerrubar(acao);
            }
        });
    }

    /** Apagar objeto é limpeza: se falhar, sobra um órfão no bucket, e a resposta não muda. */
    private static void executarSemDerrubar(Runnable acao) {
        try {
            acao.run();
        } catch (RuntimeException e) {
            LOG.error("Objeto ficou órfão no armazenamento", e);
        }
    }
}
