package online.trilha.api.parcela;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioDetalheDto.Fase;
import online.trilha.api.negocio.NegocioService;
import online.trilha.api.negocio.PapelNoNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

@Service
@Transactional(readOnly = true)
public class ParcelaService {

    private final NegocioService negocios;
    private final ParcelaRepository parcelas;

    public ParcelaService(NegocioService negocios, ParcelaRepository parcelas) {
        this.negocios = negocios;
        this.parcelas = parcelas;
    }

    /**
     * As parcelas de um negócio, conforme quem pergunta:
     *
     *   admin      — tudo, com o rateio e o controle de cobrança;
     *   vendedor   — o básico (é a liquidez dele; o quanto é dele está nos repasses);
     *   corretores — na trilha, o básico e o rateio, só para leitura (decisão de 01/dez:
     *                "quanto o comprador paga por mês e quanto vai para quem");
     *                no fechamento, lista vazia.
     *
     * Negócio fora do recorte = 404.
     */
    public List<ParcelaDto> doNegocio(RecorteDeAcesso recorte, UUID negocioId) {
        Negocio negocio = negocios.visivel(recorte, negocioId);
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, negocio);

        Function<Parcela, ParcelaDto> forma = switch (papel) {
            case admin -> ParcelaDto::completo;
            case vendedor -> ParcelaDto::basico;
            case corretor_principal, corretor ->
                    NegocioService.fase(negocio) == Fase.trilha ? ParcelaDto::comRateio : null;
        };
        if (forma == null) return List.of();
        return parcelas.doNegocio(negocioId).stream().map(forma).toList();
    }
}
