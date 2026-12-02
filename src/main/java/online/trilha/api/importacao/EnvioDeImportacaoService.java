package online.trilha.api.importacao;

import online.trilha.api.conta.ContaRepository;
import online.trilha.api.importacao.LeitorDeEstoque.UnidadeLida;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraRepository;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.infra.ia.IaOcupadaException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static online.trilha.api.importacao.NormalizacaoDaLeitura.*;

/**
 * O envio do arquivo: registra a importação, pede a leitura à IA e grava as
 * linhas para a conferência — o enviarArquivo do painel.
 *
 * A chamada à IA fica FORA de transação: ela pode levar dezenas de segundos,
 * e não há motivo para segurar uma conexão do banco esperando. Por isso a
 * importação nasce numa transação (processando) e termina em outra
 * (aguardando_revisao, ou erro com o motivo).
 */
@Service
public class EnvioDeImportacaoService {

    private final ImportacaoRepository importacoes;
    private final ImportacaoLinhaRepository linhas;
    private final IncorporadoraRepository incorporadoras;
    private final ContaRepository contas;
    private final LeitorDeEstoque leitor;
    private final ImportacaoService conferencia;
    private final TransactionTemplate transacao;

    public EnvioDeImportacaoService(ImportacaoRepository importacoes, ImportacaoLinhaRepository linhas,
                                    IncorporadoraRepository incorporadoras, ContaRepository contas,
                                    LeitorDeEstoque leitor, ImportacaoService conferencia,
                                    TransactionTemplate transacao) {
        this.importacoes = importacoes;
        this.linhas = linhas;
        this.incorporadoras = incorporadoras;
        this.contas = contas;
        this.leitor = leitor;
        this.conferencia = conferencia;
        this.transacao = transacao;
    }

    public ImportacaoDto enviar(RecorteDeAcesso recorte, UUID incorporadoraId, String contexto, MultipartFile arquivo) {
        if (!recorte.admin()) throw new SemPermissaoException("Só o admin da Trilha importa estoque.");
        if (incorporadoraId == null) throw new RegraDeNegocioException("Escolha a incorporadora.");
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraDeNegocioException("Anexe o arquivo com a lista de unidades.");
        }
        Incorporadora incorporadora = incorporadoras.findById(incorporadoraId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Incorporadora não encontrada."));

        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException e) {
            throw new RegraDeNegocioException("Não foi possível ler o arquivo enviado.");
        }
        String nome = arquivo.getOriginalFilename() == null ? "arquivo" : arquivo.getOriginalFilename();
        String mime = arquivo.getContentType();
        LeitorDeEstoque.Metodo metodo = LeitorDeEstoque.escolherMetodo(nome, mime);

        UUID id = transacao.execute(t -> {
            Importacao nova = new Importacao();
            nova.setIncorporadora(incorporadora);
            nova.setCriadoPor(contas.getReferenceById(recorte.usuario().id()));
            nova.setArquivoNome(nome);
            nova.setArquivoTipo(mime);
            nova.setMetodoLeitura(metodo.name());
            nova.setContexto(contexto == null || contexto.isBlank() ? null : contexto.trim());
            nova.setStatus(ImportacaoStatus.processando);
            return importacoes.saveAndFlush(nova).getId();
        });

        try {
            LeitorDeEstoque.Leitura leitura = leitor.ler(bytes, nome, mime, contexto, metodo);
            transacao.executeWithoutResult(t -> gravarLeitura(id, leitura));
        } catch (IaOcupadaException e) {
            // Congestionamento e arquivo ilegível pedem reações opostas ("tente em
            // cinco minutos" × "cadastre à mão"): a marca OCUPADA| é a do painel.
            registrarErro(id, "OCUPADA|" + e.getDetalhe());
        } catch (RuntimeException e) {
            registrarErro(id, e.getMessage() == null ? "Falha desconhecida na leitura." : e.getMessage());
        }
        return conferencia.detalhe(recorte, id);
    }

    private void gravarLeitura(UUID id, LeitorDeEstoque.Leitura leitura) {
        Importacao importacao = importacoes.findById(id).orElseThrow();
        List<UnidadeLida> comPreco = leitura.unidades().stream().filter(u -> numero(u.valor()) != null).toList();
        if (comPreco.isEmpty()) {
            importacao.setStatus(ImportacaoStatus.erro);
            importacao.setErro("A IA não encontrou nenhuma unidade com preço neste arquivo. Confira se é a tabela certa.");
            return;
        }
        for (int i = 0; i < comPreco.size(); i++) {
            UnidadeLida u = comPreco.get(i);
            ImportacaoLinha l = new ImportacaoLinha();
            l.setImportacao(importacao);
            l.setOrdem(i);
            l.setIdentificacao(texto(u.identificacao()));
            l.setTipologia(texto(u.tipologia()));
            l.setValor(numero(u.valor()));
            l.setNumQuartos(inteiro(u.numQuartos()));
            l.setNumSuites(inteiro(u.numSuites()));
            l.setNumBanheiros(inteiro(u.numBanheiros()));
            l.setNumVagas(inteiro(u.numVagas()));
            l.setMetrosQuadrados(numero(u.metrosQuadrados()));
            l.setAreaTotal(numero(u.areaTotal()));
            l.setAreaGarden(numero(u.areaGarden()));
            l.setPosicaoSolar(texto(u.posicaoSolar()));
            l.setNumeroMatricula(texto(u.numeroMatricula()));
            l.setMatriculaVaga(texto(u.matriculaVaga()));
            l.setObservacao(texto(u.observacao()));
            l.setOrigem(texto(u.origem()));
            l.setAlertas(alertas(u, comPreco));
            linhas.save(l);
        }
        importacao.setStatus(ImportacaoStatus.aguardando_revisao);
        importacao.setEmpreendimentoDetectado(texto(leitura.empreendimento()));
        importacao.setEnderecoDetectado(texto(leitura.endereco()));
    }

    private void registrarErro(UUID id, String mensagem) {
        transacao.executeWithoutResult(t -> {
            Importacao importacao = importacoes.findById(id).orElseThrow();
            importacao.setStatus(ImportacaoStatus.erro);
            importacao.setErro(mensagem);
        });
    }
}
