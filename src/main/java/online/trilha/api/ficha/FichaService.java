package online.trilha.api.ficha;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioDetalheDto.Fase;
import online.trilha.api.negocio.NegocioService;
import online.trilha.api.negocio.PapelNoNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * As fichas do negócio — os dados pessoais que vão para o contrato.
 *
 * Quem não pode ler uma ficha recebe 404, o mesmo de "não existe": não fica
 * sabendo nem se ela foi preenchida. Quem pode ler e ela ainda não existe
 * também recebe 404, com a mensagem dizendo que falta preencher.
 */
@Service
@Transactional(readOnly = true)
public class FichaService {

    private static final String NAO_ENCONTRADA = "Ficha não encontrada.";

    private final NegocioService negocios;
    private final FichaQualificacaoRepository fichasComprador;
    private final FichaVendedorRepository fichasVendedor;

    public FichaService(NegocioService negocios, FichaQualificacaoRepository fichasComprador,
                        FichaVendedorRepository fichasVendedor) {
        this.negocios = negocios;
        this.fichasComprador = fichasComprador;
        this.fichasVendedor = fichasVendedor;
    }

    /**
     * Ficha do comprador: o admin sempre; o corretor principal enquanto o negócio
     * está no fechamento (é ele quem cuida do comprador e preenche a ficha).
     * Na trilha os corretores veem só o nome, no detalhe do negócio. O vendedor nunca.
     */
    public FichaCompradorDto doComprador(RecorteDeAcesso recorte, UUID negocioId) {
        Negocio negocio = negocios.visivel(recorte, negocioId);
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, negocio);
        boolean pode = papel == PapelNoNegocio.admin
                || (papel == PapelNoNegocio.corretor_principal && NegocioService.fase(negocio) == Fase.fechamento);
        if (!pode) throw new RecursoNaoEncontradoException(NAO_ENCONTRADA);

        return fichasComprador.findById(negocioId)
                .map(FichaCompradorDto::new)
                .orElseThrow(() -> new RecursoNaoEncontradoException("A ficha do comprador ainda não foi preenchida."));
    }

    /** Ficha do vendedor pessoa física: o admin e o próprio vendedor. Os corretores nunca. */
    public FichaVendedorDto doVendedor(RecorteDeAcesso recorte, UUID negocioId) {
        Negocio negocio = negocios.visivel(recorte, negocioId);
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, negocio);
        if (papel != PapelNoNegocio.admin && papel != PapelNoNegocio.vendedor) {
            throw new RecursoNaoEncontradoException(NAO_ENCONTRADA);
        }

        return fichasVendedor.findById(negocioId)
                .map(FichaVendedorDto::new)
                .orElseThrow(() -> new RecursoNaoEncontradoException("A ficha do vendedor ainda não foi preenchida."));
    }
}
