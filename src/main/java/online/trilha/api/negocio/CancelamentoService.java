package online.trilha.api.negocio;

import online.trilha.api.conta.ContaRepository;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.proposta.Proposta;
import online.trilha.api.proposta.PropostaRepository;
import online.trilha.api.proposta.PropostaStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Cancelar o negócio — o cancelar_negocio do painel (conferido igual à produção).
 *
 * Três escritas que não podem ficar pela metade, numa transação: o negócio vira
 * cancelado (com o motivo), a proposta que o originou vira "cancelada" (ela não
 * foi recusada nem invalidada: era um negócio que caiu) e a unidade vai para o
 * destino escolhido. Só a Trilha cancela, em qualquer fase menos quitado.
 *
 * Fica para o Sprint 6: o que acontece com as parcelas e as cobranças do Asaas
 * de um negócio cancelado já em trilha. O painel também não mexe nelas aqui.
 */
@Service
@Transactional
public class CancelamentoService {

    private final NegocioService negocios;
    private final NegocioRepository negocioRepo;
    private final PropostaRepository propostas;
    private final ImovelRepository imoveis;
    private final ContaRepository contas;

    public CancelamentoService(NegocioService negocios, NegocioRepository negocioRepo, PropostaRepository propostas,
                               ImovelRepository imoveis, ContaRepository contas) {
        this.negocios = negocios;
        this.negocioRepo = negocioRepo;
        this.propostas = propostas;
        this.imoveis = imoveis;
        this.contas = contas;
    }

    public void cancelar(RecorteDeAcesso recorte, UUID negocioId, CancelamentoDto dados) {
        negocioRepo.travar(negocioId);
        Negocio n = negocios.visivel(recorte, negocioId);
        if (!recorte.admin()) throw new SemPermissaoException("Só a Trilha cancela negócio.");
        if (n.getStatus() == NegocioStatus.cancelado) {
            throw new RegraDeNegocioException("Este negócio já está cancelado.");
        }
        if (n.getStatus() == NegocioStatus.quitado) {
            throw new RegraDeNegocioException("Negócio quitado não se cancela.");
        }

        String motivo = dados.motivo().trim();
        OffsetDateTime agora = OffsetDateTime.now();
        n.setStatus(NegocioStatus.cancelado);
        n.setCanceladoMotivo(motivo);
        n.setCanceladoEm(agora);

        Proposta p = propostas.travar(n.getProposta().getId()).orElseThrow();
        p.setStatus(PropostaStatus.cancelada);
        p.setMotivoDecisao(motivo);
        p.setDecididaEm(agora);
        p.setDecididaPor(contas.getReferenceById(recorte.usuario().id()));

        imoveis.travar(n.getImovel().getId()).orElseThrow().setStatus(
                dados.destino() == CancelamentoDto.Destino.disponivel ? ImovelStatus.disponivel : ImovelStatus.indisponivel);
    }
}
