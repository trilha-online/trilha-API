package online.trilha.api.conta;

import online.trilha.api.infra.exception.RecursoNaoEncontradoException;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Regras que protegem o acesso administrativo da Trilha. No Supabase eram os
 * triggers conta_guarda_protegida e conta_guarda_ultimo_admin. Toda alteração
 * de ativo, tipo ou exclusão de conta passa por aqui.
 */
@Service
@Transactional(readOnly = true)
public class ContaService {

    private final ContaRepository contas;

    public ContaService(ContaRepository contas) {
        this.contas = contas;
    }

    @Transactional
    public Conta desativar(UUID contaId) {
        Conta conta = buscar(contaId);
        if (conta.isProtegido()) {
            throw new RegraDeNegocioException("Esta é a conta principal da Trilha e não pode ser desativada.");
        }
        garantirQueNaoEOUltimoAdmin(conta,
                "Este é o único administrador ativo da Trilha. Cadastre outro antes de desativar este.");
        conta.setAtivo(false);
        return conta;
    }

    @Transactional
    public Conta reativar(UUID contaId) {
        Conta conta = buscar(contaId);
        conta.setAtivo(true);
        return conta;
    }

    @Transactional
    public Conta alterarTipo(UUID contaId, ContaTipo novoTipo) {
        Conta conta = buscar(contaId);
        if (conta.getTipo() == novoTipo) {
            return conta;
        }
        if (conta.isProtegido()) {
            throw new RegraDeNegocioException("A conta principal da Trilha tem de continuar sendo administradora.");
        }
        garantirQueNaoEOUltimoAdmin(conta,
                "Este é o único administrador ativo da Trilha. Cadastre outro antes de trocar o tipo deste.");
        conta.setTipo(novoTipo);
        return conta;
    }

    @Transactional
    public void excluir(UUID contaId) {
        Conta conta = buscar(contaId);
        if (conta.isProtegido()) {
            throw new RegraDeNegocioException("Esta é a conta principal da Trilha e não pode ser apagada.");
        }
        garantirQueNaoEOUltimoAdmin(conta,
                "Este é o único administrador ativo da Trilha. Cadastre outro antes de remover este.");
        contas.delete(conta);
    }

    private void garantirQueNaoEOUltimoAdmin(Conta conta, String mensagem) {
        if (conta.getTipo() != ContaTipo.trilha_admin || !conta.isAtivo()) {
            return;
        }
        long outrosAdminsAtivos = contas.travarAdminsAtivos().stream()
                .filter(admin -> !admin.getId().equals(conta.getId()))
                .count();
        if (outrosAdminsAtivos == 0) {
            throw new RegraDeNegocioException(mensagem);
        }
    }

    private Conta buscar(UUID contaId) {
        return contas.findById(contaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
    }
}
