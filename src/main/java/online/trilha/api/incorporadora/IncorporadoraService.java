package online.trilha.api.incorporadora;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.opcaopagamento.OpcaoPagamentoDto;
import online.trilha.api.opcaopagamento.OpcaoPagamentoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class IncorporadoraService {

    private final IncorporadoraRepository incorporadoras;
    private final OpcaoPagamentoRepository opcoes;

    public IncorporadoraService(IncorporadoraRepository incorporadoras, OpcaoPagamentoRepository opcoes) {
        this.incorporadoras = incorporadoras;
        this.opcoes = opcoes;
    }

    public List<IncorporadoraDto> listar(RecorteDeAcesso recorte) {
        return visiveis(recorte).stream().map(i -> paraQuemPergunta(recorte, i)).toList();
    }

    /** Fora do recorte = 404, igual a "não existe". */
    public IncorporadoraDto buscar(RecorteDeAcesso recorte, UUID id) {
        return paraQuemPergunta(recorte, buscarVisivel(recorte, id));
    }

    /** Opções de pagamento de uma incorporadora visível. Quem vê a incorporadora mas não as opções recebe lista vazia. */
    public List<OpcaoPagamentoDto> opcoesDePagamento(RecorteDeAcesso recorte, UUID incorporadoraId) {
        buscarVisivel(recorte, incorporadoraId);
        return opcoes.visiveisDaIncorporadora(incorporadoraId, recorte.admin(),
                        recorte.incorporadoraPropria(), recorte.incorporadoraVinculo())
                .stream().map(OpcaoPagamentoDto::new).toList();
    }

    private Incorporadora buscarVisivel(RecorteDeAcesso recorte, UUID id) {
        return visiveis(recorte).stream()
                .filter(i -> i.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Incorporadora não encontrada."));
    }

    private List<Incorporadora> visiveis(RecorteDeAcesso recorte) {
        return incorporadoras.visiveis(recorte.admin(), recorte.usuario().id(),
                recorte.incorporadoraVinculo(), recorte.parceiroProprio());
    }

    /** Dados completos só para o admin e para a própria incorporadora. */
    private IncorporadoraDto paraQuemPergunta(RecorteDeAcesso recorte, Incorporadora i) {
        boolean propria = i.getConta() != null && i.getConta().getId().equals(recorte.usuario().id());
        return recorte.admin() || propria ? IncorporadoraDto.completo(i) : IncorporadoraDto.resumo(i);
    }
}
