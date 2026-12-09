package online.trilha.api.parceiro;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.negocio.NegocioService;
import online.trilha.api.negocio.NegocioStatus;
import online.trilha.api.negocio.NegocioDetalheDto.Fase;
import online.trilha.api.parcela.PagamentoService;
import online.trilha.api.parcela.Parcela;
import online.trilha.api.parcela.ParcelaRepository;
import online.trilha.api.parcela.ParcelaStatus;
import online.trilha.api.parcela.Vencimentos;
import online.trilha.api.proposta.Proposta;
import online.trilha.api.proposta.PropostaCorretor;
import online.trilha.api.proposta.PropostaCorretorRepository;
import online.trilha.api.repasse.Repasse;
import online.trilha.api.repasse.RepasseRepository;
import online.trilha.api.repasse.RepasseStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** A visão consolidada do corretor: ver ComissaoDoCorretorDto. Só leitura. */
@Service
@Transactional(readOnly = true)
public class ComissaoDoCorretorService {

    private static final Set<RepasseStatus> A_RECEBER =
            EnumSet.of(RepasseStatus.aguardando_pagamento, RepasseStatus.pronto, RepasseStatus.enviado, RepasseStatus.falhou);

    private final ParceiroRepository parceiros;
    private final NegocioRepository negocios;
    private final PropostaCorretorRepository divisoes;
    private final ParcelaRepository parcelas;
    private final RepasseRepository repasses;

    public ComissaoDoCorretorService(ParceiroRepository parceiros, NegocioRepository negocios,
                                     PropostaCorretorRepository divisoes, ParcelaRepository parcelas,
                                     RepasseRepository repasses) {
        this.parceiros = parceiros;
        this.negocios = negocios;
        this.divisoes = divisoes;
        this.parcelas = parcelas;
        this.repasses = repasses;
    }

    /** A do próprio corretor que pergunta. */
    public ComissaoDoCorretorDto minha(RecorteDeAcesso recorte) {
        if (recorte.parceiroProprio() == null) {
            throw new SemPermissaoException("Só corretores têm a visão da própria comissão.");
        }
        return montar(recorte.parceiroProprio());
    }

    /** A de um corretor: a Trilha abre a de qualquer um; o corretor, só a dele (a de outro = 404). */
    public ComissaoDoCorretorDto de(RecorteDeAcesso recorte, UUID corretorId) {
        if (!recorte.admin()) {
            if (recorte.parceiroProprio() == null) {
                throw new SemPermissaoException("Só a Trilha e o próprio corretor veem esta comissão.");
            }
            if (!recorte.parceiroProprio().equals(corretorId)) {
                throw new RecursoNaoEncontradoException("Corretor não encontrado.");
            }
        }
        return montar(corretorId);
    }

    private ComissaoDoCorretorDto montar(UUID corretorId) {
        Parceiro corretor = parceiros.findById(corretorId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Corretor não encontrado."));
        LocalDate hoje = LocalDate.now(Vencimentos.BRASILIA);

        List<ComissaoDoCorretorDto.Negocio> lista = new ArrayList<>();
        for (Negocio n : negocios.visiveis(false, null, corretorId)) {
            if (NegocioService.fase(n) != Fase.trilha) continue;
            lista.add(item(n, corretorId, hoje));
        }
        lista.sort(Comparator.comparing((ComissaoDoCorretorDto.Negocio i) -> i.tempo().inicio(),
                Comparator.nullsLast(Comparator.reverseOrder())));

        BigDecimal recebido = lista.stream().map(i -> i.comissao().recebido()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal aReceber = lista.stream().map(i -> i.comissao().aReceber()).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ComissaoDoCorretorDto(corretor.getId(), corretor.getNome(), recebido.add(aReceber), recebido,
                aReceber, lista);
    }

    private ComissaoDoCorretorDto.Negocio item(Negocio n, UUID corretorId, LocalDate hoje) {
        Proposta p = n.getProposta();
        List<Parcela> doNegocio = parcelas.doNegocio(n.getId());
        List<Repasse> dele = repasses.visiveisDoNegocio(n.getId(), false, false, corretorId);
        PropostaCorretor divisao = divisoes.daProposta(p.getId()).stream()
                .filter(d -> d.getParceiro().getId().equals(corretorId)).findFirst().orElse(null);

        BigDecimal recebido = soma(dele, r -> r.getStatus() == RepasseStatus.concluido
                || (r.getStatus() == RepasseStatus.cancelado && PagamentoService.REPASSADO_NO_ANTIGO.equals(r.getErro())));
        BigDecimal aReceber = soma(dele, r -> A_RECEBER.contains(r.getStatus()));

        int parcelasPagas = (int) doNegocio.stream()
                .filter(x -> x.getNumero() >= 1 && x.getStatus() == ParcelaStatus.paga).count();
        Parcela comum = doNegocio.stream().filter(x -> x.getNumero() == 2).findFirst()
                .orElse(doNegocio.stream().filter(x -> x.getNumero() >= 1).findFirst().orElse(null));

        return new ComissaoDoCorretorDto.Negocio(
                n.getId(), n.getStatus(), n.getComprador().getNome(),
                n.getEmpreendimento().getNome(), n.getImovel().getIdentificacao(),
                p.getValorImovel(), p.getValorBase(),
                new ComissaoDoCorretorDto.Tempo(n.getJornadaInicio(), p.getPrazoMeses(),
                        mesDaTrilha(n, p.getPrazoMeses(), hoje), parcelasPagas),
                new ComissaoDoCorretorDto.Comissao(
                        divisao != null && divisao.isPrincipal(),
                        divisao == null ? null : divisao.getPercentual(),
                        divisao == null ? null : divisao.getValorMensal(),
                        recebido.add(aReceber), recebido, aReceber),
                new ComissaoDoCorretorDto.VisaoGeral(p.getValorParcela(),
                        comum == null ? null : comum.getValorVendedor(),
                        comum == null ? null : comum.getValorCorretores(),
                        comum == null ? null : comum.getValorTrilha()));
    }

    /** Pelo calendário, contando o mês em curso; para no cancelamento e no fim do prazo. */
    static Integer mesDaTrilha(Negocio n, int prazo, LocalDate hoje) {
        if (n.getJornadaInicio() == null) return null;
        if (n.getStatus() == NegocioStatus.quitado) return prazo;
        LocalDate inicio = n.getJornadaInicio().atZoneSameInstant(Vencimentos.BRASILIA).toLocalDate();
        LocalDate ate = n.getStatus() == NegocioStatus.cancelado && n.getCanceladoEm() != null
                ? n.getCanceladoEm().atZoneSameInstant(Vencimentos.BRASILIA).toLocalDate() : hoje;
        long mes = ChronoUnit.MONTHS.between(inicio, ate) + 1;
        return (int) Math.max(1, Math.min(prazo, mes));
    }

    private static BigDecimal soma(List<Repasse> lista, Predicate<Repasse> filtro) {
        return lista.stream().filter(filtro).map(Repasse::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
