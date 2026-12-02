package online.trilha.api.importacao;

import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.empreendimento.EmpreendimentoRepository;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.importacao.ImportacaoFormularios.*;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * A conferência e a aplicação de uma importação de estoque — o
 * app/actions/importacao.ts do painel e a função aplicar_importacao, que saiu
 * do banco. Só o admin da Trilha importa estoque.
 *
 * Fluxo: a IA lê o arquivo e grava as linhas (aguardando_revisao) → o admin
 * escolhe o empreendimento, confere o plano e ajusta linhas → aplica (tudo
 * numa transação: ou entra tudo, ou nada) ou descarta.
 */
@Service
@Transactional
public class ImportacaoService {

    private final ImportacaoRepository importacoes;
    private final ImportacaoLinhaRepository linhas;
    private final ImovelRepository imoveis;
    private final EmpreendimentoRepository empreendimentos;

    public ImportacaoService(ImportacaoRepository importacoes, ImportacaoLinhaRepository linhas,
                             ImovelRepository imoveis, EmpreendimentoRepository empreendimentos) {
        this.importacoes = importacoes;
        this.linhas = linhas;
        this.imoveis = imoveis;
        this.empreendimentos = empreendimentos;
    }

    @Transactional(readOnly = true)
    public List<ImportacaoDto> listar(RecorteDeAcesso recorte) {
        exigirAdmin(recorte);
        return importacoes.maisRecentes().stream().map(ImportacaoDto::resumo).toList();
    }

    /** A tela de conferência: as linhas e, se o empreendimento já foi escolhido, o plano. */
    @Transactional(readOnly = true)
    public ImportacaoDto detalhe(RecorteDeAcesso recorte, UUID id) {
        exigirAdmin(recorte);
        Importacao importacao = buscar(id);
        List<ImportacaoLinha> lidas = linhas.daImportacao(id);

        if (importacao.getEmpreendimento() == null || importacao.getStatus() != ImportacaoStatus.aguardando_revisao) {
            return ImportacaoDto.completo(importacao, lidas.stream().map(l -> linha(l, l.getAcao(),
                    l.getImovel() == null ? null : l.getImovel().getId(), null)).toList(), null, null);
        }
        PlanoDeImportacao plano = PlanoDeImportacao.calcular(lidas,
                imoveis.doEmpreendimento(importacao.getEmpreendimento().getId()));
        return ImportacaoDto.completo(importacao,
                plano.itens().stream().map(it -> linha(it.linha(), it.acao(),
                        it.existente() == null ? null : it.existente().getId(),
                        it.existente() == null ? null : it.existente().getValor())).toList(),
                plano.desaparecidas().stream()
                        .map(d -> new ImportacaoDto.Desaparecida(d.getId(), d.getIdentificacao(), d.getValor()))
                        .toList(),
                plano.resumo());
    }

    /** Liga a importação a um empreendimento da mesma incorporadora, ou cria um novo nela. */
    public ImportacaoDto vincular(RecorteDeAcesso recorte, UUID id, Vincular dados) {
        exigirAdmin(recorte);
        Importacao importacao = emRevisao(id);

        Empreendimento empreendimento;
        if (dados.empreendimentoId() != null) {
            empreendimento = empreendimentos.findById(dados.empreendimentoId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Empreendimento não encontrado."));
            if (!empreendimento.getIncorporadora().getId().equals(importacao.getIncorporadora().getId())) {
                throw new RegraDeNegocioException("Este empreendimento é de outra incorporadora.");
            }
        } else {
            if (dados.novoNome() == null || dados.novoNome().isBlank()) {
                throw new RegraDeNegocioException("Escolha um empreendimento ou informe o nome do novo.");
            }
            empreendimento = new Empreendimento();
            empreendimento.setIncorporadora(importacao.getIncorporadora());
            empreendimento.setNome(dados.novoNome().trim());
            empreendimento.setEndereco(dados.novoEndereco() == null || dados.novoEndereco().isBlank()
                    ? null : dados.novoEndereco().trim());
            empreendimento = empreendimentos.saveAndFlush(empreendimento);
        }
        importacao.setEmpreendimento(empreendimento);
        importacoes.saveAndFlush(importacao);
        return detalhe(recorte, id);
    }

    /** Ajuste manual na conferência: incluir ou não, identificação, valor. */
    public ImportacaoDto alterarLinha(RecorteDeAcesso recorte, UUID id, UUID linhaId, AlterarLinha dados) {
        exigirAdmin(recorte);
        emRevisao(id);
        ImportacaoLinha linha = linhas.findById(linhaId)
                .filter(l -> l.getImportacao().getId().equals(id))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Linha não encontrada."));
        if (dados.incluir() != null) linha.setIncluir(dados.incluir());
        if (dados.identificacao() != null) {
            linha.setIdentificacao(dados.identificacao().isBlank() ? null : dados.identificacao().trim());
        }
        if (dados.valor() != null) {
            if (dados.valor().signum() <= 0) throw new RegraDeNegocioException("O valor precisa ser maior que zero.");
            linha.setValor(dados.valor());
        }
        linhas.saveAndFlush(linha);
        return detalhe(recorte, id);
    }

    /**
     * Aplica a importação numa transação só: cria as novas, atualiza as
     * disponíveis, tira do estoque as disponíveis que sumiram do arquivo e fecha
     * a importação. A importação e as unidades do empreendimento ficam travadas
     * durante a aplicação, e o plano é refeito aqui, sobre as unidades travadas.
     */
    public Aplicada aplicar(RecorteDeAcesso recorte, UUID id) {
        exigirAdmin(recorte);
        Importacao importacao = importacoes.travar(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Importação não encontrada."));
        exigirEmRevisao(importacao);
        if (importacao.getEmpreendimento() == null) {
            throw new RegraDeNegocioException("Escolha o empreendimento antes de aplicar.");
        }
        UUID empreendimentoId = importacao.getEmpreendimento().getId();

        List<ImportacaoLinha> lidas = linhas.daImportacao(id);
        conferirLinhasIncluidas(lidas);

        PlanoDeImportacao plano = PlanoDeImportacao.calcular(lidas, imoveis.travarDoEmpreendimento(empreendimentoId));
        int criadas = 0, atualizadas = 0;
        for (PlanoDeImportacao.Item item : plano.itens()) {
            ImportacaoLinha linha = item.linha();
            if (!linha.isIncluir()) continue;
            linha.setAcao(item.acao());
            if (item.acao() == LinhaAcao.criar) {
                Imovel novo = new Imovel();
                novo.setEmpreendimento(importacao.getEmpreendimento());
                novo.setStatus(ImovelStatus.disponivel);
                copiar(linha, novo);
                linha.setImovel(imoveis.save(novo));
                criadas++;
            } else if (item.acao() == LinhaAcao.atualizar) {
                copiar(linha, item.existente());
                linha.setImovel(item.existente());
                atualizadas++;
            } else {
                linha.setImovel(item.existente());
            }
        }
        plano.desaparecidas().forEach(i -> i.setStatus(ImovelStatus.indisponivel));

        importacao.setStatus(ImportacaoStatus.aplicada);
        importacoes.flush();
        return new Aplicada(criadas, atualizadas, plano.desaparecidas().size(), empreendimentoId);
    }

    public ImportacaoDto descartar(RecorteDeAcesso recorte, UUID id) {
        exigirAdmin(recorte);
        Importacao importacao = buscar(id);
        if (importacao.getStatus() == ImportacaoStatus.aplicada) {
            throw new RegraDeNegocioException("Esta importação já foi aplicada e não pode ser descartada.");
        }
        importacao.setStatus(ImportacaoStatus.descartada);
        importacoes.saveAndFlush(importacao);
        return ImportacaoDto.resumo(importacao);
    }

    // ---------------------------------------------------------------- regras

    /**
     * Antes de gravar, o que no painel virava erro genérico do banco: toda linha
     * incluída precisa de identificação, e sem repetir dentro do arquivo.
     */
    private static void conferirLinhasIncluidas(List<ImportacaoLinha> lidas) {
        Set<String> vistas = new HashSet<>();
        for (ImportacaoLinha l : lidas) {
            if (!l.isIncluir()) continue;
            String chave = PlanoDeImportacao.chave(l.getIdentificacao());
            if (chave.isEmpty()) {
                throw new RegraDeNegocioException("A linha " + (l.getOrdem() + 1)
                        + " está sem identificação. Corrija ou desmarque antes de aplicar.");
            }
            if (!vistas.add(chave)) {
                throw new RegraDeNegocioException("A unidade \"" + l.getIdentificacao().trim()
                        + "\" aparece mais de uma vez no arquivo. Desmarque a repetida antes de aplicar.");
            }
        }
    }

    private static void exigirAdmin(RecorteDeAcesso recorte) {
        if (!recorte.admin()) throw new SemPermissaoException("Só o admin da Trilha importa estoque.");
    }

    private Importacao buscar(UUID id) {
        return importacoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Importação não encontrada."));
    }

    private Importacao emRevisao(UUID id) {
        Importacao importacao = buscar(id);
        exigirEmRevisao(importacao);
        return importacao;
    }

    private static void exigirEmRevisao(Importacao importacao) {
        switch (importacao.getStatus()) {
            case aguardando_revisao -> { }
            case aplicada -> throw new RegraDeNegocioException("Esta importação já foi aplicada.");
            case descartada -> throw new RegraDeNegocioException("Esta importação foi descartada.");
            default -> throw new RegraDeNegocioException("Esta importação não está pronta para revisão.");
        }
    }

    private static void copiar(ImportacaoLinha l, Imovel i) {
        i.setIdentificacao(l.getIdentificacao().trim());
        i.setTipologia(l.getTipologia());
        i.setValor(l.getValor());
        i.setNumQuartos(l.getNumQuartos());
        i.setNumSuites(l.getNumSuites());
        i.setNumBanheiros(l.getNumBanheiros());
        i.setNumVagas(l.getNumVagas());
        i.setMetrosQuadrados(l.getMetrosQuadrados());
        i.setAreaTotal(l.getAreaTotal());
        i.setAreaGarden(l.getAreaGarden());
        i.setPosicaoSolar(l.getPosicaoSolar());
        i.setNumeroMatricula(l.getNumeroMatricula());
        i.setMatriculaVaga(l.getMatriculaVaga());
        i.setObservacao(l.getObservacao());
    }

    private static ImportacaoDto.Linha linha(ImportacaoLinha l, LinhaAcao acao, UUID imovelId,
                                             java.math.BigDecimal valorAtual) {
        return new ImportacaoDto.Linha(l.getId(), l.getOrdem(), l.getIdentificacao(), l.getTipologia(), l.getValor(),
                l.getNumQuartos(), l.getNumSuites(), l.getNumBanheiros(), l.getNumVagas(),
                l.getMetrosQuadrados(), l.getAreaTotal(), l.getAreaGarden(), l.getPosicaoSolar(),
                l.getNumeroMatricula(), l.getMatriculaVaga(), l.getObservacao(), l.getOrigem(),
                l.getAlertas(), l.isIncluir(), acao, imovelId, valorAtual);
    }
}
