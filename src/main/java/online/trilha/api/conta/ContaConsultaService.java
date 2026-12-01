package online.trilha.api.conta;

import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * A leitura das contas, separada do ContaService (que guarda as regras de
 * desativar, trocar tipo e apagar). Fora do recorte = 404.
 */
@Service
@Transactional(readOnly = true)
public class ContaConsultaService {

    private final ContaRepository contas;

    public ContaConsultaService(ContaRepository contas) {
        this.contas = contas;
    }

    public List<ContaDto> listar(RecorteDeAcesso recorte) {
        return visiveis(recorte).stream().map(c -> ContaDto.de(c, recorte.admin())).toList();
    }

    public ContaDto buscar(RecorteDeAcesso recorte, UUID id) {
        return visiveis(recorte).stream()
                .filter(c -> c.getId().equals(id))
                .findFirst()
                .map(c -> ContaDto.de(c, recorte.admin()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
    }

    private List<Conta> visiveis(RecorteDeAcesso recorte) {
        return contas.visiveis(recorte.admin(), recorte.usuario().id(), recorte.incorporadoraPropria());
    }
}
