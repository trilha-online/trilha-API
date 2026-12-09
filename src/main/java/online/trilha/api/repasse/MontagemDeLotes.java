package online.trilha.api.repasse;

import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.parceiro.Parceiro;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Montar os lotes — montar_lotes_repasse do painel — e achar a chave Pix de um
 * lote — chave_pix_do_lote (as duas conferidas iguais à produção).
 *
 * Um lote = um Pix por pessoa: todos os repasses prontos do mesmo vendedor
 * (pela incorporadora do negócio) ou do mesmo corretor, somados, de negócios
 * não cancelados. Repasse de valor zero não vira Pix: é dado por concluído.
 */
@Component
public class MontagemDeLotes {

    private final RepasseRepository repasses;
    private final RepasseLoteRepository lotes;

    public MontagemDeLotes(RepasseRepository repasses, RepasseLoteRepository lotes) {
        this.repasses = repasses;
        this.lotes = lotes;
    }

    private record Quem(RepasseBeneficiario beneficiario, UUID incorporadora, UUID parceiro) {
    }

    /** Monta os lotes do dia. Devolve quantos lotes nasceram. */
    @Transactional
    public int montar(LocalDate data) {
        repasses.concluirZeradosSemLote();
        Map<Quem, List<Repasse>> grupos = new LinkedHashMap<>();
        for (Repasse r : repasses.prontosSemLote()) {
            Quem quem = r.getBeneficiario() == RepasseBeneficiario.vendedor
                    ? new Quem(r.getBeneficiario(), r.getNegocio().getIncorporadora().getId(), idDe(r.getParceiro()))
                    : new Quem(r.getBeneficiario(), null, idDe(r.getParceiro()));
            grupos.computeIfAbsent(quem, k -> new ArrayList<>()).add(r);
        }

        for (List<Repasse> doGrupo : grupos.values()) {
            Repasse primeiro = doGrupo.get(0);
            RepasseLote l = new RepasseLote();
            l.setDataRef(data);
            l.setBeneficiario(primeiro.getBeneficiario());
            if (primeiro.getBeneficiario() == RepasseBeneficiario.vendedor) {
                l.setIncorporadora(primeiro.getNegocio().getIncorporadora());
            }
            l.setParceiro(primeiro.getParceiro());
            l.setValor(doGrupo.stream().map(Repasse::getValor).reduce(BigDecimal.ZERO, BigDecimal::add));
            l.setStatus(LoteStatus.preparado);
            RepasseLote salvo = lotes.save(l);
            doGrupo.forEach(r -> r.setLote(salvo));
        }
        return grupos.size();
    }

    /** Nome, chave e tipo declarado de quem recebe o lote. Sem chave = nulo. */
    public record Chave(String nome, String chave, online.trilha.api.comum.ChavePixTipo tipo) {
    }

    /**
     * Corretor: o cadastro dele. Vendedor: a incorporadora; no proprietário PF,
     * a chave da ficha do vendedor mais recente vence a do cadastro (e a ficha
     * não guarda o tipo — fica para deduzir pelo formato).
     */
    public Chave chaveDo(RepasseLote lote) {
        if (lote.getBeneficiario() == RepasseBeneficiario.corretor) {
            Parceiro p = lote.getParceiro();
            return new Chave(p.getNome(), limpa(p.getChavePix()), p.getChavePixTipo());
        }
        Incorporadora i = lote.getIncorporadora();
        boolean pf = i.getTipo() == IncorporadoraTipo.proprietario_pf;
        String nome = pf && i.getRespNome() != null ? i.getRespNome() : i.getNome();
        if (pf) {
            String daFicha = lotes.chaveDaFichaDoVendedor(lote.getId()).map(MontagemDeLotes::limpa).orElse(null);
            if (daFicha != null) return new Chave(nome, daFicha, null);
        }
        return new Chave(nome, limpa(i.getChavePix()), i.getChavePixTipo());
    }

    private static UUID idDe(Parceiro p) {
        return p == null ? null : p.getId();
    }

    private static String limpa(String chave) {
        return chave == null || chave.isBlank() ? null : chave.trim();
    }
}
