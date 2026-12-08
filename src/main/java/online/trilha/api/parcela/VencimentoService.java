package online.trilha.api.parcela;

import online.trilha.api.configfinanceiro.ConfigFinanceiroRepository;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.negocio.NegocioService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Trocar as datas — definir_primeiro_vencimento e definir_vencimento_ato do
 * painel. Só a Trilha. Vale também antes de a trilha começar: a data fica no
 * negócio e as parcelas nascem com ela.
 *
 * Depois que uma parcela foi cobrada no Asaas ou paga, as datas daquele grupo
 * não mudam mais (as mensais juntas; o ato sozinho).
 */
@Service
@Transactional
public class VencimentoService {

    private final NegocioService negocios;
    private final NegocioRepository negocioRepo;
    private final ParcelaRepository parcelas;
    private final ConfigFinanceiroRepository config;

    public VencimentoService(NegocioService negocios, NegocioRepository negocioRepo, ParcelaRepository parcelas,
                             ConfigFinanceiroRepository config) {
        this.negocios = negocios;
        this.negocioRepo = negocioRepo;
        this.parcelas = parcelas;
        this.config = config;
    }

    /** A 1ª parcela vence nesta data; as outras são refeitas a partir dela. */
    public void primeiroVencimento(RecorteDeAcesso recorte, UUID negocioId, LocalDate data) {
        Negocio n = daTrilha(recorte, negocioId, "Só a Trilha define o vencimento das parcelas.");
        List<Parcela> mensais = parcelas.doNegocio(negocioId).stream().filter(p -> p.getNumero() >= 1).toList();
        if (mensais.stream().anyMatch(VencimentoService::jaCobradaOuPaga)) {
            throw new RegraDeNegocioException("Há parcela já cobrada ou paga nesta trilha: as datas não podem mais mudar.");
        }
        int dia = config.findById(true).map(c -> c.getDiaVencimento()).orElse(10);
        n.setPrimeiroVencimento(data);
        mensais.forEach(p -> p.setVencimento(Vencimentos.daParcela(data, p.getNumero(), dia)));
    }

    /** O ato vence nesta data. Não mexe nas parcelas mensais. */
    public void vencimentoDoAto(RecorteDeAcesso recorte, UUID negocioId, LocalDate data) {
        Negocio n = daTrilha(recorte, negocioId, "Só a Trilha define o vencimento do ato.");
        List<Parcela> ato = parcelas.doNegocio(negocioId).stream().filter(p -> p.getNumero() == 0).toList();
        if (ato.stream().anyMatch(VencimentoService::jaCobradaOuPaga)) {
            throw new RegraDeNegocioException("O ato já foi cobrado ou pago: a data não pode mais mudar.");
        }
        n.setAtoVencimento(data);
        ato.forEach(p -> p.setVencimento(data));
    }

    private Negocio daTrilha(RecorteDeAcesso recorte, UUID negocioId, String recusa) {
        negocioRepo.travar(negocioId);
        Negocio n = negocios.visivel(recorte, negocioId);
        if (!recorte.admin()) throw new SemPermissaoException(recusa);
        return n;
    }

    private static boolean jaCobradaOuPaga(Parcela p) {
        return p.getAsaasCobrancaId() != null || p.getStatus() == ParcelaStatus.paga;
    }
}
