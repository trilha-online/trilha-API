package online.trilha.api.parcela;

import online.trilha.api.conta.ContaRepository;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.NegocioService;
import online.trilha.api.repasse.RepasseRepository;
import online.trilha.api.repasse.RepasseStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A conciliação das parcelas sem o Asaas — o parcelas.ts do painel, mais
 * pagar_no_sistema_antigo, desfazer_pagamento_sistema_antigo e o gatilho
 * parcela_move_repasses (conferidos iguais à produção). Só a Trilha.
 *
 *   - Marcar paga: os repasses da parcela ficam prontos para o Pix. Desfazer
 *     devolve os prontos para "aguardando pagamento" (os que já saíram num
 *     lote não voltam).
 *   - Paga no sistema antigo (negócio trazido do sistema PHP, já em andamento):
 *     a parcela fica paga e os repasses dela são cancelados — quem repassou foi
 *     o sistema antigo, e marcar do jeito normal geraria Pix de novo. Desfazer
 *     devolve os repasses e a parcela fica aberta.
 *
 * Quando o webhook do Asaas entrar, é a mesma escrita de "paga".
 */
@Service
@Transactional
public class PagamentoService {

    public static final String REPASSADO_NO_ANTIGO = "Repassado pelo sistema antigo";

    private final NegocioService negocios;
    private final ParcelaRepository parcelas;
    private final RepasseRepository repasses;
    private final ContaRepository contas;

    public PagamentoService(NegocioService negocios, ParcelaRepository parcelas, RepasseRepository repasses,
                            ContaRepository contas) {
        this.negocios = negocios;
        this.parcelas = parcelas;
        this.repasses = repasses;
        this.contas = contas;
    }

    /** Registrar o pagamento. Devolve o id do negócio. */
    public UUID marcarPaga(RecorteDeAcesso recorte, UUID parcelaId) {
        Parcela p = daTrilha(recorte, parcelaId, "Só a Trilha registra pagamento de parcela.");
        if (p.getStatus() == ParcelaStatus.paga) throw new RegraDeNegocioException("Esta parcela já está paga.");
        pagar(recorte, p);
        moverRepasses(p, RepasseStatus.aguardando_pagamento, RepasseStatus.pronto);
        return p.getNegocio().getId();
    }

    /** Desfazer: marcar errado acontece, e sem volta ninguém marca. */
    public UUID desfazer(RecorteDeAcesso recorte, UUID parcelaId) {
        Parcela p = daTrilha(recorte, parcelaId, "Só a Trilha registra pagamento de parcela.");
        if (p.getStatus() != ParcelaStatus.paga) throw new RegraDeNegocioException("Esta parcela não está paga.");

        if (p.isPagaNoSistemaAntigo()) {
            // Os repasses cancelados por causa do sistema antigo voltam a esperar o pagamento.
            repasses.daParcela(p.getId()).stream()
                    .filter(r -> r.getStatus() == RepasseStatus.cancelado && REPASSADO_NO_ANTIGO.equals(r.getErro()))
                    .forEach(r -> {
                        r.setStatus(RepasseStatus.aguardando_pagamento);
                        r.setErro(null);
                    });
            p.setPagaNoSistemaAntigo(false);
        } else {
            moverRepasses(p, RepasseStatus.pronto, RepasseStatus.aguardando_pagamento);
        }
        p.setStatus(ParcelaStatus.aberta);
        p.setPagoEm(null);
        p.setPagoPor(null);
        return p.getNegocio().getId();
    }

    /** Paga e repassada pelo sistema antigo, antes da migração. */
    public UUID pagarNoSistemaAntigo(RecorteDeAcesso recorte, UUID parcelaId) {
        Parcela p = daTrilha(recorte, parcelaId, "Só a Trilha registra pagamento do sistema antigo.");
        if (!p.getNegocio().isDoSistemaAntigo()) {
            throw new RegraDeNegocioException("Este negócio não está marcado como do sistema antigo.");
        }
        if (p.getStatus() == ParcelaStatus.paga) throw new RegraDeNegocioException("Esta parcela já está paga.");
        if (p.getAsaasCobrancaId() != null) {
            throw new RegraDeNegocioException(
                    "Esta parcela já tem cobrança no Asaas: ela é do painel, não do sistema antigo.");
        }
        pagar(recorte, p);
        p.setPagaNoSistemaAntigo(true);
        repasses.daParcela(p.getId()).stream()
                .filter(r -> r.getLote() == null)
                .filter(r -> r.getStatus() == RepasseStatus.aguardando_pagamento || r.getStatus() == RepasseStatus.pronto)
                .forEach(r -> {
                    r.setStatus(RepasseStatus.cancelado);
                    r.setErro(REPASSADO_NO_ANTIGO);
                });
        return p.getNegocio().getId();
    }

    // ------------------------------------------------------------------ apoio

    /** A parcela travada, se quem pede enxerga o negócio (senão 404) e é a Trilha (senão 403). */
    private Parcela daTrilha(RecorteDeAcesso recorte, UUID parcelaId, String recusa) {
        Parcela p = parcelas.travar(parcelaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Parcela não encontrada."));
        try {
            negocios.visivel(recorte, p.getNegocio().getId());
        } catch (RecursoNaoEncontradoException e) {
            throw new RecursoNaoEncontradoException("Parcela não encontrada.");
        }
        if (!recorte.admin()) throw new SemPermissaoException(recusa);
        return p;
    }

    private void pagar(RecorteDeAcesso recorte, Parcela p) {
        p.setStatus(ParcelaStatus.paga);
        p.setPagoEm(OffsetDateTime.now());
        p.setPagoPor(contas.getReferenceById(recorte.usuario().id()));
    }

    /** parcela_move_repasses: só os repasses que estão no status de partida mudam. */
    private void moverRepasses(Parcela p, RepasseStatus de, RepasseStatus para) {
        repasses.daParcela(p.getId()).stream().filter(r -> r.getStatus() == de).forEach(r -> r.setStatus(para));
    }
}
