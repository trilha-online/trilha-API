package online.trilha.api.ficha;

import online.trilha.api.chavepix.AvisosDeChavePix;
import online.trilha.api.chavepix.ChavePixDono;
import online.trilha.api.chavepix.ChavePixOrigem;
import online.trilha.api.checklist.AndamentoDoFechamento;
import online.trilha.api.checklist.ChecklistAtor;
import online.trilha.api.checklist.ChecklistItemRepository;
import online.trilha.api.checklist.ChecklistStatus;
import online.trilha.api.checklist.ChecklistTipo;
import online.trilha.api.checklist.Fechamento;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraTipo;
import online.trilha.api.infra.acesso.RecorteDeAcesso;
import online.trilha.api.infra.exception.RegraDeNegocioException;
import online.trilha.api.infra.exception.SemPermissaoException;
import online.trilha.api.negocio.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Predicate;

import static online.trilha.api.ficha.FichaFormularios.temConjuge;
import static online.trilha.api.infra.validacao.Documentos.digitos;
import static online.trilha.api.infra.validacao.Documentos.telefoneNacional;

/**
 * Salvar as fichas do negócio — o ficha.ts e o ficha-vendedor.ts do painel, mais
 * os gatilhos ficha_conclui_tarefa e ficha_vendedor_conclui_tarefa e as regras
 * pode_editar_ficha e pode_editar_ficha_vendedor (conferidas iguais à produção).
 *
 * Salvar a ficha CONCLUI a tarefa de formulário dela, se estiver pendente — e,
 * se era a última, o fechamento acaba ali. Editar depois continua permitido
 * enquanto o negócio não for cancelado: endereço errado se corrige, não se
 * reabre tarefa.
 *
 * Ficha do comprador: a Trilha e o corretor principal (este só no fechamento —
 * na trilha o corretor só lê, decisão de 01/dez).
 * Ficha do vendedor: a Trilha e o próprio vendedor. Salva, os dados voltam para
 * o cadastro do proprietário PF: é o dado mais recente, e o próximo negócio já
 * nasce com ele. Os do cônjuge ficam só na ficha.
 *
 * Fica para o Sprint 6: registrar a troca de chave Pix e avisar o dono
 * (ficha_vendedor_troca_chave_pix).
 */
@Service
@Transactional
public class FichaEscritaService {

    private final NegocioService negocios;
    private final NegocioRepository negocioRepo;
    private final FichaQualificacaoRepository fichas;
    private final FichaVendedorRepository fichasVendedor;
    private final ChecklistItemRepository tarefas;
    private final AndamentoDoFechamento andamento;
    private final ContaRepository contas;
    private final AvisosDeChavePix chaves;

    public FichaEscritaService(NegocioService negocios, NegocioRepository negocioRepo,
                               FichaQualificacaoRepository fichas, FichaVendedorRepository fichasVendedor,
                               ChecklistItemRepository tarefas, AndamentoDoFechamento andamento,
                               ContaRepository contas, AvisosDeChavePix chaves) {
        this.negocios = negocios;
        this.negocioRepo = negocioRepo;
        this.fichas = fichas;
        this.fichasVendedor = fichasVendedor;
        this.tarefas = tarefas;
        this.andamento = andamento;
        this.contas = contas;
        this.chaves = chaves;
    }

    public FichaCompradorDto salvarComprador(RecorteDeAcesso recorte, UUID negocioId, FichaFormularios.FichaComprador dados) {
        Negocio n = travado(recorte, negocioId);
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, n);
        boolean pode = papel == PapelNoNegocio.admin
                || (papel == PapelNoNegocio.corretor_principal && NegocioService.fase(n) == NegocioDetalheDto.Fase.fechamento);
        if (!pode) throw new SemPermissaoException("Você não pode editar esta ficha.");
        naoCancelado(n);

        FichaFormularios.Comprador c = dados.comprador();
        boolean casado = temConjuge(c.estadoCivil());
        FichaFormularios.Pessoa j = casado ? dados.conjuge() : null;

        FichaQualificacao f = fichas.findById(negocioId).orElseGet(() -> {
            FichaQualificacao nova = new FichaQualificacao();
            nova.setNegocio(n);
            return nova;
        });
        f.setNome(c.nome().trim());
        f.setEmail(c.email().trim().toLowerCase());
        f.setTelefone(telefoneNacional(c.telefone()));
        f.setCpf(digitos(c.cpf()));
        f.setRg(c.rg().trim());
        f.setRgEmissor(c.rgEmissor().trim());
        f.setEndereco(c.endereco().trim());
        f.setProfissao(c.profissao().trim());
        f.setEstadoCivil(c.estadoCivil());
        f.setRegimeBens(casado ? c.regimeBens() : null);
        f.setConjugeNome(j == null ? null : j.nome().trim());
        f.setConjugeEmail(j == null ? null : j.email().trim().toLowerCase());
        f.setConjugeTelefone(j == null ? null : telefoneNacional(j.telefone()));
        f.setConjugeCpf(j == null ? null : digitos(j.cpf()));
        f.setConjugeRg(j == null ? null : j.rg().trim());
        f.setConjugeRgEmissor(j == null ? null : j.rgEmissor().trim());
        f.setConjugeEndereco(j == null ? null : j.endereco().trim());
        f.setConjugeProfissao(j == null ? null : j.profissao().trim());
        Conta quem = contas.getReferenceById(recorte.usuario().id());
        f.setPreenchidaPor(quem);
        f = fichas.saveAndFlush(f);

        // ficha_conclui_tarefa: os formulários do corretor que ainda estão pendentes.
        concluirFormularios(n, quem, t -> t.getAtor() == ChecklistAtor.parceiro);
        return new FichaCompradorDto(f);
    }

    public FichaVendedorDto salvarVendedor(RecorteDeAcesso recorte, UUID negocioId, FichaFormularios.FichaVendedor dados) {
        Negocio n = travado(recorte, negocioId);
        PapelNoNegocio papel = PapelNoNegocio.de(recorte, n);
        if (papel != PapelNoNegocio.admin && papel != PapelNoNegocio.vendedor) {
            throw new SemPermissaoException("Você não pode editar estes dados.");
        }
        naoCancelado(n);

        FichaFormularios.Vendedor v = dados.vendedor();
        FichaFormularios.PessoaVendedor j = temConjuge(v.estadoCivil()) ? dados.conjuge() : null;
        FichaFormularios.Banco b = dados.banco() == null ? new FichaFormularios.Banco(null, null, null, null) : dados.banco();

        Incorporadora dono = n.getIncorporadora();
        java.util.Optional<FichaVendedor> existente = fichasVendedor.findById(negocioId);
        // ficha_vendedor_troca_chave_pix: na ficha nova, compara com a chave do cadastro do vendedor.
        String chaveAntesDaFicha = existente.map(FichaVendedor::getChavePix).orElse(dono.getChavePix());
        FichaVendedor f = existente.orElseGet(() -> {
            FichaVendedor nova = new FichaVendedor();
            nova.setNegocio(n);
            return nova;
        });
        f.setNome(v.nome().trim());
        f.setEmail(v.email().trim().toLowerCase());
        f.setTelefone(telefoneNacional(v.telefone()));
        f.setCpf(digitos(v.cpf()));
        f.setRg(ouNulo(v.rg()));
        f.setEndereco(ouNulo(v.endereco()));
        f.setProfissao(ouNulo(v.profissao()));
        f.setEstadoCivil(v.estadoCivil());
        f.setConjugeNome(j == null ? null : j.nome().trim());
        f.setConjugeEmail(j == null ? null : j.email().trim().toLowerCase());
        f.setConjugeTelefone(j == null ? null : telefoneNacional(j.telefone()));
        f.setConjugeCpf(j == null ? null : digitos(j.cpf()));
        f.setConjugeRg(j == null ? null : ouNulo(j.rg()));
        f.setConjugeEndereco(j == null ? null : ouNulo(j.endereco()));
        f.setConjugeProfissao(j == null ? null : ouNulo(j.profissao()));
        f.setBanco(ouNulo(b.banco()));
        f.setAgencia(ouNulo(b.agencia()));
        f.setContaNumero(ouNulo(b.contaNumero()));
        f.setChavePix(ouNulo(b.chavePix()));
        Conta quem = contas.getReferenceById(recorte.usuario().id());
        f.setPreenchidaPor(quem);
        f = fichasVendedor.saveAndFlush(f);
        chaves.seMudou(ChavePixDono.incorporadora, dono.getId(), ChavePixOrigem.ficha_vendedor, n,
                chaveAntesDaFicha, f.getChavePix(), null, null, quem.getId());

        // De volta ao cadastro, só do proprietário PF.
        if (dono.getTipo() == IncorporadoraTipo.proprietario_pf) {
            String chaveAntesDoCadastro = dono.getChavePix();
            dono.setNome(f.getNome());
            dono.setEmail(f.getEmail());
            dono.setTelefone(f.getTelefone());
            dono.setRespNome(f.getNome());
            dono.setRespEmail(f.getEmail());
            dono.setRespTelefone(f.getTelefone());
            dono.setRespCpf(f.getCpf());
            dono.setRespRg(f.getRg());
            dono.setRespEndereco(f.getEndereco());
            dono.setRespProfissao(f.getProfissao());
            dono.setRespEstadoCivil(f.getEstadoCivil().name());
            dono.setBanco(f.getBanco());
            dono.setAgencia(f.getAgencia());
            dono.setContaNumero(f.getContaNumero());
            dono.setChavePix(f.getChavePix());
            // incorporadora_troca_chave_pix: o cadastro também mudou (o tipo fica como estava, como no painel).
            String tipo = dono.getChavePixTipo() == null ? null : dono.getChavePixTipo().name();
            chaves.seMudou(ChavePixDono.incorporadora, dono.getId(), ChavePixOrigem.incorporadora, null,
                    chaveAntesDoCadastro, dono.getChavePix(), tipo, tipo, quem.getId());
        }

        // ficha_vendedor_conclui_tarefa: os formulários da etapa do vendedor que ainda estão pendentes.
        concluirFormularios(n, quem, t -> Fechamento.ETAPA_VENDEDOR.equals(t.getEtapa()));
        return new FichaVendedorDto(f);
    }

    // ------------------------------------------------------------------ apoio

    private Negocio travado(RecorteDeAcesso recorte, UUID negocioId) {
        negocioRepo.travar(negocioId);
        return negocios.visivel(recorte, negocioId);
    }

    private static void naoCancelado(Negocio n) {
        if (n.getStatus() == NegocioStatus.cancelado) {
            throw new RegraDeNegocioException("Este negócio foi cancelado: a ficha não muda mais.");
        }
    }

    private void concluirFormularios(Negocio n, Conta quem, Predicate<online.trilha.api.checklist.ChecklistItem> daFicha) {
        OffsetDateTime agora = OffsetDateTime.now();
        tarefas.doNegocio(n.getId()).stream()
                .filter(t -> t.getTipo() == ChecklistTipo.formulario && t.getStatus() == ChecklistStatus.pendente)
                .filter(daFicha)
                .forEach(t -> {
                    t.setStatus(ChecklistStatus.concluido);
                    t.setConcluidoPor(quem);
                    t.setConcluidoEm(agora);
                });
        andamento.seguir(n);
    }

    private static String ouNulo(String t) {
        return t == null || t.isBlank() ? null : t.trim();
    }
}
