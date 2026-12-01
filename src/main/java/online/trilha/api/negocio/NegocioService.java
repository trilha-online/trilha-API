package online.trilha.api.negocio;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.negocio.NegocioDetalheDto.*;
import online.trilha.api.proposta.Proposta;
import online.trilha.api.proposta.PropostaCorretorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class NegocioService {

    private final NegocioRepository negocios;
    private final PropostaCorretorRepository divisoes;

    public NegocioService(NegocioRepository negocios, PropostaCorretorRepository divisoes) {
        this.negocios = negocios;
        this.divisoes = divisoes;
    }

    public List<NegocioDto> listar(RecorteDeAcesso recorte) {
        return visiveis(recorte).stream().map(NegocioDto::new).toList();
    }

    /**
     * O negócio aberto, com o que cada um pode ver (matriz de permissões, "Corretor no negócio"):
     *
     *   comprador  — admin: completo. Corretor principal no fechamento: completo (é ele quem
     *                cuida do comprador). Na trilha, todos os corretores: só o nome.
     *                Vendedor e corretor que só acompanha o fechamento: nada.
     *   comissão   — admin: a divisão inteira. Corretor: só a própria linha. Vendedor: nada.
     *   motivo da condição especial — admin e vendedor.
     *   link do comprador — todos que veem o negócio, menos quando cancelado
     *                (a página pública não mostra dado pessoal; é a mesma regra do painel).
     *
     * Fora do recorte = 404, igual a "não existe".
     */
    public NegocioDetalheDto detalhe(RecorteDeAcesso recorte, UUID id) {
        Negocio n = visivel(recorte, id);
        Proposta p = n.getProposta();
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, n);
        Fase fase = fase(n);
        boolean admin = papel == PapelNoNegocio.admin;
        boolean corretor = papel == PapelNoNegocio.corretor_principal || papel == PapelNoNegocio.corretor;
        boolean cancelado = n.getStatus() == NegocioStatus.cancelado;

        Comprador comprador = null;
        if (admin || (papel == PapelNoNegocio.corretor_principal && fase == Fase.fechamento)) {
            comprador = Comprador.completo(n.getComprador());
        } else if (corretor && fase == Fase.trilha) {
            comprador = Comprador.soNome(n.getComprador());
        }

        var principal = n.getParceiro();
        return new NegocioDetalheDto(
                n.getId(), p.getCodigo(), n.getStatus(), fase, papel,
                n.getCreatedAt(), n.getJornadaInicio(),
                admin ? n.isDoSistemaAntigo() : null,
                cancelado ? new Cancelamento(n.getCanceladoMotivo(), n.getCanceladoEm()) : null,
                new Local(n.getIncorporadora().getId(), n.getIncorporadora().getNome(), n.getIncorporadora().getTipo(),
                        n.getEmpreendimento().getId(), n.getEmpreendimento().getNome(),
                        n.getImovel().getId(), n.getImovel().getIdentificacao()),
                principal == null,
                principal == null ? null
                        : new Corretor(principal.getId(), principal.getNome(), principal.getIncorporadora() == null),
                new Condicao(p.getPrazoMeses(), p.getValorParcela(), p.getValorImovel(), p.getValorTabela(),
                        p.isCondicaoEspecial(),
                        admin || papel == PapelNoNegocio.vendedor ? p.getMotivoCondicao() : null),
                comprador,
                admin || corretor ? comissao(recorte, p, admin) : null,
                cancelado ? null : n.getToken());
    }

    /** O negócio, se o recorte enxerga. Fora do recorte = 404, igual a "não existe". */
    public Negocio visivel(RecorteDeAcesso recorte, UUID id) {
        return visiveis(recorte).stream()
                .filter(n -> n.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Negócio não encontrado."));
    }

    /** A trilha começa quando o fechamento termina; um negócio cancelado fica na fase em que parou. */
    private static Fase fase(Negocio n) {
        return switch (n.getStatus()) {
            case em_jornada, em_quitacao, quitado -> Fase.trilha;
            case em_fechamento -> Fase.fechamento;
            case cancelado -> n.getJornadaInicio() != null ? Fase.trilha : Fase.fechamento;
        };
    }

    private List<Comissao> comissao(RecorteDeAcesso recorte, Proposta p, boolean admin) {
        return divisoes.daProposta(p.getId()).stream()
                .filter(d -> admin || d.getParceiro().getId().equals(recorte.parceiroProprio()))
                .map(d -> new Comissao(d.getParceiro().getId(), d.getParceiro().getNome(), d.isPrincipal(),
                        d.getPercentual(), d.getValorMensal(), d.getValorTotal()))
                .toList();
    }

    private List<Negocio> visiveis(RecorteDeAcesso recorte) {
        return negocios.visiveis(recorte.admin(), recorte.incorporadoraPropria(), recorte.parceiroProprio());
    }
}
