package online.trilha.api.infra.acesso;

import online.trilha.api.incorporadora.IncorporadoraRepository;
import online.trilha.api.infra.security.UsuarioLogado;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parceiro.ParceiroRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Monta o recorte de acesso de quem está logado, a cada requisição. */
@Service
@Transactional(readOnly = true)
public class RecorteService {

    private final IncorporadoraRepository incorporadoras;
    private final ParceiroRepository parceiros;

    public RecorteService(IncorporadoraRepository incorporadoras, ParceiroRepository parceiros) {
        this.incorporadoras = incorporadoras;
        this.parceiros = parceiros;
    }

    public RecorteDeAcesso de(UsuarioLogado usuario) {
        return switch (usuario.tipo()) {
            case trilha_admin -> new RecorteDeAcesso(usuario, true, null, null, null);
            case incorporadora -> new RecorteDeAcesso(usuario, false,
                    incorporadoras.idAtivaDaConta(usuario.id()).orElse(null), null, null);
            case parceiro -> parceiros.ativoDaConta(usuario.id())
                    .map(p -> new RecorteDeAcesso(usuario, false, null, p.getId(), vinculoAtivo(p)))
                    .orElseGet(() -> new RecorteDeAcesso(usuario, false, null, null, null));
        };
    }

    /** A incorporadora do vínculo só vale enquanto ela também estiver ativa. */
    private UUID vinculoAtivo(Parceiro parceiro) {
        var incorporadora = parceiro.getIncorporadora();
        return incorporadora != null && incorporadora.isAtivo() ? incorporadora.getId() : null;
    }
}
