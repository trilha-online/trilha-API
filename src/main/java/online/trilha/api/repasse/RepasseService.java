package online.trilha.api.repasse;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioService;
import online.trilha.api.negocio.PapelNoNegocio;
import online.trilha.api.repasse.RepassesDto.Item;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class RepasseService {

    private final NegocioService negocios;
    private final RepasseRepository repasses;

    public RepasseService(NegocioService negocios, RepasseRepository repasses) {
        this.negocios = negocios;
        this.repasses = repasses;
    }

    /** Os repasses do negócio que quem pergunta enxerga, com as somas. Negócio fora do recorte = 404. */
    public RepassesDto doNegocio(RecorteDeAcesso recorte, UUID negocioId) {
        Negocio negocio = negocios.visivel(recorte, negocioId);
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, negocio);
        boolean admin = papel == PapelNoNegocio.admin;

        List<Repasse> lista = repasses.visiveisDoNegocio(negocioId, admin,
                papel == PapelNoNegocio.vendedor, recorte.parceiroProprio());

        BigDecimal total = soma(lista.stream().filter(r -> r.getStatus() != RepasseStatus.cancelado).toList());
        BigDecimal recebido = soma(lista.stream().filter(r -> r.getStatus() == RepasseStatus.concluido).toList());

        return new RepassesDto(total, recebido, total.subtract(recebido),
                lista.stream().map(r -> item(r, admin)).toList());
    }

    private static BigDecimal soma(List<Repasse> lista) {
        return lista.stream().map(Repasse::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Item item(Repasse r, boolean admin) {
        var corretor = r.getParceiro();
        return new Item(r.getId(), r.getParcela().getNumero(), r.getParcela().getVencimento(), r.getBeneficiario(),
                corretor == null ? null : corretor.getId(), corretor == null ? null : corretor.getNome(),
                r.getValor(), r.getStatus(), r.getEnviadoEm(), r.getConcluidoEm(),
                admin ? r.getErro() : null,
                admin ? r.getTentativas() : null,
                admin && r.getLote() != null ? r.getLote().getId() : null);
    }
}
