package online.trilha.api.opcaopagamento;

import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.empreendimento.EmpreendimentoService;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraRepository;
import online.trilha.api.incorporadora.IncorporadoraService;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A troca das opções de pagamento — no Supabase, a função salvar_opcoes_pagamento.
 *
 * Salvar substitui a lista INTEIRA ("estas passam a ser as opções"), numa
 * transação só: apagar e inserir em dois passos separados deixaria a
 * incorporadora sem opção nenhuma se o segundo falhasse. Quem altera: o admin
 * e a própria incorporadora (o vendedor). Quem só enxerga recebe 403; quem nem
 * enxerga, 404.
 *
 * As propostas já feitas não mudam: os números delas ficaram congelados no dia.
 */
@Service
@Transactional(readOnly = true)
public class OpcaoPagamentoService {

    private final OpcaoPagamentoRepository opcoes;
    private final IncorporadoraRepository incorporadoras;
    private final IncorporadoraService incorporadoraService;
    private final EmpreendimentoService empreendimentos;

    public OpcaoPagamentoService(OpcaoPagamentoRepository opcoes, IncorporadoraRepository incorporadoras,
                                 IncorporadoraService incorporadoraService, EmpreendimentoService empreendimentos) {
        this.opcoes = opcoes;
        this.incorporadoras = incorporadoras;
        this.incorporadoraService = incorporadoraService;
        this.empreendimentos = empreendimentos;
    }

    /** O padrão da incorporadora, e junto (se vier) a comissão dela — ou as duas coisas valem, ou nenhuma. */
    @Transactional
    public List<OpcaoPagamentoDto> salvarPadrao(RecorteDeAcesso recorte, UUID incorporadoraId, SalvarOpcoesDto dados) {
        incorporadoraService.buscar(recorte, incorporadoraId); // 404 se não enxerga
        exigirQuePodeAlterar(recorte, incorporadoraId);
        conferirAtoCabeNaEntrada(dados);

        Incorporadora incorporadora = travar(incorporadoraId);
        if (dados.percentualComissao() != null) {
            incorporadora.setPercentualComissao(dados.percentualComissao());
        }
        opcoes.apagarPadrao(incorporadoraId);
        return gravar(dados, incorporadora, null);
    }

    /** As opções próprias de um empreendimento: substituem o padrão inteiro. Lista vazia = volta ao padrão. */
    @Transactional
    public List<OpcaoPagamentoDto> salvarDoEmpreendimento(RecorteDeAcesso recorte, UUID empreendimentoId,
                                                         SalvarOpcoesDto dados) {
        Empreendimento empreendimento = empreendimentos.buscar(recorte, empreendimentoId); // 404 se não enxerga
        UUID incorporadoraId = empreendimento.getIncorporadora().getId();
        exigirQuePodeAlterar(recorte, incorporadoraId);
        if (dados.percentualComissao() != null) {
            throw new RegraDeNegocioException(
                    "A comissão é da incorporadora: ela muda no padrão, não nas opções de um empreendimento.");
        }
        conferirAtoCabeNaEntrada(dados);

        Incorporadora incorporadora = travar(incorporadoraId);
        opcoes.apagarDoEmpreendimento(empreendimentoId);
        return gravar(dados, incorporadora, empreendimento);
    }

    private static void exigirQuePodeAlterar(RecorteDeAcesso recorte, UUID incorporadoraId) {
        if (!recorte.admin() && !incorporadoraId.equals(recorte.incorporadoraPropria())) {
            throw new SemPermissaoException("Você não tem permissão para editar estas opções.");
        }
    }

    /** O ato sai de dentro da entrada: não pode ser maior que ela. */
    private static void conferirAtoCabeNaEntrada(SalvarOpcoesDto dados) {
        for (int i = 0; i < dados.opcoes().size(); i++) {
            var o = dados.opcoes().get(i);
            if (ato(o).compareTo(o.percentualEntrada()) > 0) {
                throw new RegraDeNegocioException(
                        "Opção " + (i + 1) + ": o ato sai de dentro da entrada — não pode ser maior que ela.");
            }
        }
    }

    private Incorporadora travar(UUID incorporadoraId) {
        return incorporadoras.travar(incorporadoraId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Incorporadora não encontrada."));
    }

    private List<OpcaoPagamentoDto> gravar(SalvarOpcoesDto dados, Incorporadora incorporadora,
                                          Empreendimento empreendimento) {
        List<OpcaoPagamento> novas = new ArrayList<>();
        for (int i = 0; i < dados.opcoes().size(); i++) {
            var o = dados.opcoes().get(i);
            OpcaoPagamento nova = new OpcaoPagamento();
            nova.setIncorporadora(incorporadora);
            nova.setEmpreendimento(empreendimento);
            nova.setOrdem((short) (i + 1));
            nova.setPercentualEntrada(o.percentualEntrada());
            nova.setPercentualAto(ato(o));
            nova.setPrazoMeses(o.prazoMeses().shortValue());
            novas.add(nova);
        }
        return opcoes.saveAllAndFlush(novas).stream().map(OpcaoPagamentoDto::new).toList();
    }

    private static BigDecimal ato(SalvarOpcoesDto.Opcao o) {
        return o.percentualAto() == null ? BigDecimal.ZERO : o.percentualAto();
    }
}
