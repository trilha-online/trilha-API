package online.trilha.api.aviso;

import online.trilha.api.conta.ContaRepository;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * O sino. O aviso é de uma empresa (a Trilha, uma incorporadora, um corretor),
 * mas o "lido" é de cada pessoa: dois admins da Trilha leem cada um o seu.
 */
@Service
@Transactional(readOnly = true)
public class AvisoService {

    private final AvisoRepository avisos;
    private final AvisoLidoRepository lidos;
    private final ContaRepository contas;

    public AvisoService(AvisoRepository avisos, AvisoLidoRepository lidos, ContaRepository contas) {
        this.avisos = avisos;
        this.lidos = lidos;
        this.contas = contas;
    }

    public SinoDto sino(RecorteDeAcesso recorte) {
        List<Aviso> lista = doSino(recorte);
        if (lista.isEmpty()) return new SinoDto(0, List.of());

        Set<UUID> jaLidos = lidos.lidosPor(recorte.usuario().id(), lista.stream().map(Aviso::getId).toList());
        List<SinoDto.Item> itens = lista.stream()
                .map(a -> new SinoDto.Item(a.getId(), a.getTipo(), a.getGravidade(), a.getTitulo(), a.getTexto(),
                        a.getLink(), a.getCreatedAt(), jaLidos.contains(a.getId())))
                .toList();
        return new SinoDto(itens.stream().filter(i -> !i.lido()).count(), itens);
    }

    /**
     * Marca avisos como lidos por quem está logado. Só marca o que a pessoa
     * enxerga no sino: id de aviso de outro é ignorado em silêncio, sem dizer
     * se ele existe. Sem ids, marca todos os do sino.
     */
    @Transactional
    public void marcarLidos(RecorteDeAcesso recorte, List<UUID> ids) {
        List<UUID> visiveis = doSino(recorte).stream().map(Aviso::getId).toList();
        List<UUID> alvo = ids == null || ids.isEmpty() ? visiveis : ids.stream().filter(visiveis::contains).toList();
        if (alvo.isEmpty()) return;

        UUID conta = recorte.usuario().id();
        Set<UUID> jaLidos = lidos.lidosPor(conta, alvo);
        for (UUID avisoId : alvo) {
            if (jaLidos.contains(avisoId)) continue;
            AvisoLido lido = new AvisoLido();
            lido.setId(new AvisoLidoId(avisoId, conta));
            lido.setAviso(avisos.getReferenceById(avisoId));
            lido.setConta(contas.getReferenceById(conta));
            lidos.save(lido);
        }
    }

    private List<Aviso> doSino(RecorteDeAcesso recorte) {
        return avisos.doSino(recorte.admin(), recorte.incorporadoraPropria(), recorte.parceiroProprio());
    }
}
