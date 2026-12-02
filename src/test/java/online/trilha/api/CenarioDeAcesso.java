package online.trilha.api;

import online.trilha.api.aviso.Aviso;
import online.trilha.api.aviso.AvisoRepository;
import online.trilha.api.checklist.*;
import online.trilha.api.comprador.Comprador;
import online.trilha.api.comum.EstadoCivil;
import online.trilha.api.ficha.*;
import online.trilha.api.importacao.*;
import online.trilha.api.parcela.*;
import online.trilha.api.repasse.*;
import online.trilha.api.comprador.CompradorRepository;
import online.trilha.api.conta.Conta;
import online.trilha.api.conta.ContaRepository;
import online.trilha.api.conta.ContaTipo;
import online.trilha.api.empreendimento.Empreendimento;
import online.trilha.api.empreendimento.EmpreendimentoRepository;
import online.trilha.api.imovel.Imovel;
import online.trilha.api.imovel.ImovelRepository;
import online.trilha.api.imovel.ImovelStatus;
import online.trilha.api.incorporadora.Incorporadora;
import online.trilha.api.incorporadora.IncorporadoraRepository;
import online.trilha.api.infra.security.TokenService;
import online.trilha.api.negocio.Negocio;
import online.trilha.api.negocio.NegocioRepository;
import online.trilha.api.negocio.NegocioStatus;
import online.trilha.api.opcaopagamento.OpcaoPagamento;
import online.trilha.api.opcaopagamento.OpcaoPagamentoRepository;
import online.trilha.api.parceiro.Parceiro;
import online.trilha.api.parceiro.ParceiroRepository;
import online.trilha.api.proposta.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Monta os personagens dos testes de permissão: contas, incorporadoras,
 * corretores, empreendimentos, imóveis e propostas. Tudo com nomes e
 * documentos únicos, para cenários de testes diferentes não se misturarem
 * no mesmo banco.
 */
@Component
public class CenarioDeAcesso {

    private final ContaRepository contas;
    private final IncorporadoraRepository incorporadoras;
    private final ParceiroRepository parceiros;
    private final EmpreendimentoRepository empreendimentos;
    private final ImovelRepository imoveis;
    private final CompradorRepository compradores;
    private final PropostaRepository propostas;
    private final PropostaCorretorRepository divisoes;
    private final TokenService tokens;
    private final OpcaoPagamentoRepository opcoes;
    private final NegocioRepository negocios;
    private final ChecklistItemRepository tarefas;
    private final ChecklistArquivoRepository arquivos;
    private final ChecklistModeloRepository modelos;
    private final FichaQualificacaoRepository fichasComprador;
    private final FichaVendedorRepository fichasVendedor;
    private final ParcelaRepository parcelas;
    private final RepasseRepository repasses;
    private final RepasseLoteRepository lotes;
    private final AvisoRepository avisos;
    private final ImportacaoRepository importacoes;
    private final ImportacaoLinhaRepository linhasImportacao;

    public CenarioDeAcesso(ContaRepository contas, IncorporadoraRepository incorporadoras,
                           ParceiroRepository parceiros, EmpreendimentoRepository empreendimentos,
                           ImovelRepository imoveis, CompradorRepository compradores,
                           PropostaRepository propostas, PropostaCorretorRepository divisoes,
                           TokenService tokens, OpcaoPagamentoRepository opcoes,
                           NegocioRepository negocios, ChecklistItemRepository tarefas,
                           ChecklistArquivoRepository arquivos,
                           FichaQualificacaoRepository fichasComprador,
                           FichaVendedorRepository fichasVendedor,
                           ParcelaRepository parcelas, RepasseRepository repasses,
                           RepasseLoteRepository lotes, AvisoRepository avisos,
                           ImportacaoRepository importacoes, ImportacaoLinhaRepository linhasImportacao,
                           ChecklistModeloRepository modelos) {
        this.contas = contas;
        this.incorporadoras = incorporadoras;
        this.parceiros = parceiros;
        this.empreendimentos = empreendimentos;
        this.imoveis = imoveis;
        this.compradores = compradores;
        this.propostas = propostas;
        this.divisoes = divisoes;
        this.tokens = tokens;
        this.opcoes = opcoes;
        this.negocios = negocios;
        this.tarefas = tarefas;
        this.arquivos = arquivos;
        this.fichasComprador = fichasComprador;
        this.fichasVendedor = fichasVendedor;
        this.parcelas = parcelas;
        this.repasses = repasses;
        this.lotes = lotes;
        this.avisos = avisos;
        this.importacoes = importacoes;
        this.linhasImportacao = linhasImportacao;
        this.modelos = modelos;
    }

    public Conta conta(ContaTipo tipo) {
        Conta conta = new Conta();
        conta.setTipo(tipo);
        conta.setNome(tipo + " de teste");
        conta.setEmail(unico("conta") + "@trilha.test");
        return contas.saveAndFlush(conta);
    }

    /** Token de login sem passar pela rota de login: os testes de permissão não testam o login. */
    public String token(Conta conta) {
        return tokens.emitir(conta).token();
    }

    public Incorporadora incorporadora(Conta dona) {
        Incorporadora i = new Incorporadora();
        i.setConta(dona);
        i.setNome(unico("Incorporadora"));
        i.setCnpj(unico("cnpj"));
        i.setEmail(unico("inc") + "@trilha.test");
        i.setTelefone("53999990000");
        i.setRespNome("Responsável");
        i.setRespCpf(unico("cpf"));
        i.setRespEmail(unico("resp") + "@trilha.test");
        i.setRespTelefone("53999990000");
        i.setChavePix(unico("pix-incorporadora"));
        return incorporadoras.saveAndFlush(i);
    }

    /** Corretor. Incorporadora nula = Parceiro Trilha (independente). */
    public Parceiro corretor(Conta conta, Incorporadora vinculo) {
        Parceiro p = new Parceiro();
        p.setConta(conta);
        p.setIncorporadora(vinculo);
        p.setNome(unico("Corretor"));
        p.setEmail(unico("corretor") + "@trilha.test");
        p.setTelefone("53999990000");
        p.setDocumento(unico("doc-corretor"));
        p.setChavePix(unico("pix-corretor"));
        return parceiros.saveAndFlush(p);
    }

    public Empreendimento empreendimento(Incorporadora dona, boolean ativo) {
        Empreendimento e = new Empreendimento();
        e.setIncorporadora(dona);
        e.setNome(unico("Empreendimento"));
        e.setAtivo(ativo);
        return empreendimentos.saveAndFlush(e);
    }

    public Imovel imovel(Empreendimento empreendimento, ImovelStatus status) {
        Imovel i = new Imovel();
        i.setEmpreendimento(empreendimento);
        i.setIdentificacao(unico("Apto"));
        i.setStatus(status);
        i.setValor(new BigDecimal("600000.00"));
        return imoveis.saveAndFlush(i);
    }

    /** Proposta numa unidade, com o corretor principal informado (pode ser nulo: venda direta). */
    public Proposta proposta(Imovel imovel, Parceiro principal) {
        Comprador c = new Comprador();
        c.setNome(unico("Comprador"));
        c.setCpf(unico("cpf"));
        c.setEmail(unico("comprador") + "@trilha.test");
        c.setTelefone("53999990000");
        compradores.saveAndFlush(c);

        Empreendimento e = imovel.getEmpreendimento();
        Proposta p = new Proposta();
        p.setImovel(imovel);
        p.setEmpreendimento(e);
        p.setIncorporadora(e.getIncorporadora());
        p.setParceiro(principal);
        p.setComprador(c);
        p.setEscopo(PropostaEscopo.incorporadora);
        p.setValorImovel(new BigDecimal("600000.00"));
        p.setPrazoMeses(24);
        p.setPercentualAto(BigDecimal.ZERO);
        p.setPercentualEntrada(new BigDecimal("20.00"));
        p.setPercentualComissao(new BigDecimal("6.00"));
        p.setValorBase(new BigDecimal("663493.17"));
        p.setValorAto(BigDecimal.ZERO);
        p.setValorParcela(new BigDecimal("6192.60"));
        p.setValorEntrada(new BigDecimal("148622.40"));
        p.setValorSaldo(new BigDecimal("514870.77"));
        p.setCondicao("{}");
        return propostas.saveAndFlush(p);
    }

    /** Um corretor que divide a comissão de uma proposta sem ser o principal. */
    public void divideComissao(Proposta proposta, Parceiro corretor) {
        comissao(proposta, corretor, false, new BigDecimal("41.67"));
    }

    /** Uma linha da divisão da comissão, com o valor mensal informado (para o teste reconhecer a linha). */
    public void comissao(Proposta proposta, Parceiro corretor, boolean principal, BigDecimal valorMensal) {
        PropostaCorretor d = new PropostaCorretor();
        d.setId(new PropostaCorretorId(proposta.getId(), corretor.getId()));
        d.setProposta(proposta);
        d.setParceiro(corretor);
        d.setPrincipal(principal);
        d.setPercentual(new BigDecimal("50.00"));
        d.setValorTotal(valorMensal.multiply(new BigDecimal("24")));
        d.setValorMensal(valorMensal);
        divisoes.saveAndFlush(d);
    }

    /** Aceita a proposta e abre o negócio dela, em fechamento. */
    public Negocio negocio(Proposta proposta) {
        proposta.setStatus(PropostaStatus.aceita);
        propostas.saveAndFlush(proposta);

        Negocio n = new Negocio();
        n.setProposta(proposta);
        n.setImovel(proposta.getImovel());
        n.setEmpreendimento(proposta.getEmpreendimento());
        n.setIncorporadora(proposta.getIncorporadora());
        n.setParceiro(proposta.getParceiro());
        n.setComprador(proposta.getComprador());
        return negocios.saveAndFlush(n);
    }

    /** O fechamento terminou: o negócio entra em trilha. */
    public Negocio emTrilha(Negocio negocio) {
        negocio.setStatus(NegocioStatus.em_jornada);
        negocio.setJornadaInicio(OffsetDateTime.now());
        return negocios.saveAndFlush(negocio);
    }

    public Negocio cancelar(Negocio negocio, String motivo) {
        negocio.setStatus(NegocioStatus.cancelado);
        negocio.setCanceladoMotivo(motivo);
        negocio.setCanceladoEm(OffsetDateTime.now());
        return negocios.saveAndFlush(negocio);
    }

    /** Uma tarefa do fechamento. Dispensada ganha um motivo (o banco exige). */
    public ChecklistItem tarefa(Negocio negocio, String etapa, int nivel, String titulo, ChecklistAtor ator,
                                ChecklistTipo tipo, boolean interna, ChecklistStatus status) {
        ChecklistItem t = new ChecklistItem();
        t.setNegocio(negocio);
        t.setEtapa(etapa);
        t.setEtapaOrdem(nivel);
        t.setOrdem(1);
        t.setTitulo(titulo);
        t.setAtor(ator);
        t.setTipo(tipo);
        t.setInterna(interna);
        t.setStatus(status);
        if (status == ChecklistStatus.nao_se_aplica) t.setDispensaMotivo("Nao se aplica neste negocio");
        if (status == ChecklistStatus.concluido) t.setConcluidoEm(OffsetDateTime.now());
        return tarefas.saveAndFlush(t);
    }

    /** Um anexo numa tarefa (só o registro; o arquivo em si mora no storage). */
    public ChecklistArquivo arquivo(ChecklistItem tarefa, String nome) {
        ChecklistArquivo a = new ChecklistArquivo();
        a.setChecklistItem(tarefa);
        a.setNegocio(tarefa.getNegocio());
        a.setCaminho(unico("fechamento/" + nome));
        a.setNomeOriginal(nome);
        a.setTipoMime("application/pdf");
        a.setTamanhoBytes(1024L);
        return arquivos.saveAndFlush(a);
    }

    /** Ficha do comprador solteiro, com RG único (para o teste reconhecer). */
    public FichaQualificacao fichaComprador(Negocio negocio) {
        FichaQualificacao f = new FichaQualificacao();
        f.setNegocio(negocio);
        f.setNome("Comprador da ficha");
        f.setEmail(unico("ficha") + "@trilha.test");
        f.setTelefone("53999990000");
        f.setCpf(unico("cpf"));
        f.setRg(unico("rg-comprador"));
        f.setRgEmissor("SSP/RS");
        f.setEndereco("Rua de teste, 1");
        f.setProfissao("Engenheiro");
        f.setEstadoCivil(EstadoCivil.solteiro);
        return fichasComprador.saveAndFlush(f);
    }

    /** Ficha do vendedor solteiro, com chave Pix única (para o teste reconhecer). */
    public FichaVendedor fichaVendedor(Negocio negocio) {
        FichaVendedor f = new FichaVendedor();
        f.setNegocio(negocio);
        f.setNome("Vendedor da ficha");
        f.setEmail(unico("vendedor") + "@trilha.test");
        f.setTelefone("53999990000");
        f.setCpf(unico("cpf"));
        f.setEstadoCivil(EstadoCivil.solteiro);
        f.setChavePix(unico("pix-vendedor"));
        return fichasVendedor.saveAndFlush(f);
    }

    /**
     * Uma parcela de R$ 6.192,60 com o rateio do exemplo de R$ 600 mil:
     * vendedor 5.500,00 + corretores 450,00 + Trilha 242,60. Paga ou em aberto.
     * O link do Asaas é único, para o teste reconhecer quem o recebe.
     */
    public Parcela parcela(Negocio negocio, int numero, boolean paga) {
        Parcela p = new Parcela();
        p.setNegocio(negocio);
        p.setNumero(numero);
        p.setVencimento(java.time.LocalDate.now().plusMonths(numero));
        p.setValor(new BigDecimal("6192.60"));
        p.setValorVendedor(new BigDecimal("5500.00"));
        p.setValorCorretores(new BigDecimal("450.00"));
        p.setValorTrilha(new BigDecimal("242.60"));
        p.setAsaasLink(unico("https://asaas.test/fatura"));
        if (paga) {
            p.setStatus(ParcelaStatus.paga);
            p.setPagoEm(OffsetDateTime.now());
            p.setValorPago(new BigDecimal("6192.60"));
        }
        return parcelas.saveAndFlush(p);
    }

    /** Repasse de uma parcela. Corretor nulo = repasse do vendedor. */
    public Repasse repasse(Parcela parcela, Parceiro corretor, String valor, RepasseStatus status) {
        Repasse r = new Repasse();
        r.setParcela(parcela);
        r.setNegocio(parcela.getNegocio());
        r.setBeneficiario(corretor == null ? RepasseBeneficiario.vendedor : RepasseBeneficiario.corretor);
        r.setParceiro(corretor);
        r.setValor(new BigDecimal(valor));
        r.setStatus(status);
        if (status == RepasseStatus.concluido) r.setConcluidoEm(OffsetDateTime.now());
        return repasses.saveAndFlush(r);
    }

    /**
     * Lote de repasse já concluído, juntando os repasses informados. Do vendedor
     * (incorporadora preenchida) ou do corretor (parceiro preenchido). Chave Pix
     * única, para o teste reconhecer quem a recebe.
     */
    public RepasseLote lote(Incorporadora incorporadora, Parceiro corretor, Repasse... juntos) {
        RepasseLote l = new RepasseLote();
        l.setDataRef(java.time.LocalDate.now());
        l.setBeneficiario(corretor == null ? RepasseBeneficiario.vendedor : RepasseBeneficiario.corretor);
        l.setIncorporadora(corretor == null ? incorporadora : null);
        l.setParceiro(corretor);
        l.setNomeBeneficiario(corretor == null ? incorporadora.getNome() : corretor.getNome());
        l.setValor(java.util.Arrays.stream(juntos).map(Repasse::getValor).reduce(BigDecimal.ZERO, BigDecimal::add));
        l.setStatus(LoteStatus.concluido);
        l.setChavePix(unico("pix-lote"));
        l.setConcluidoEm(OffsetDateTime.now());
        RepasseLote salvo = lotes.saveAndFlush(l);
        for (Repasse r : juntos) {
            r.setLote(salvo);
            repasses.saveAndFlush(r);
        }
        return salvo;
    }

    /** Aviso no sino. Incorporadora e corretor nulos = aviso da Trilha. Título único. */
    public Aviso aviso(Incorporadora incorporadora, Parceiro corretor) {
        Aviso a = new Aviso();
        a.setTipo("teste");
        a.setTitulo(unico("Aviso"));
        a.setIncorporadora(incorporadora);
        a.setParceiro(corretor);
        return avisos.saveAndFlush(a);
    }

    /** Opção de pagamento padrão da incorporadora (sem empreendimento). */
    public OpcaoPagamento opcao(Incorporadora incorporadora, int ordem) {
        OpcaoPagamento o = new OpcaoPagamento();
        o.setIncorporadora(incorporadora);
        o.setOrdem((short) ordem);
        o.setPercentualEntrada(new BigDecimal("20.00"));
        o.setPercentualAto(BigDecimal.ZERO);
        o.setPrazoMeses((short) 24);
        return opcoes.saveAndFlush(o);
    }

    /** Opção própria de um empreendimento (substitui o padrão da incorporadora), 20% de entrada, sem ato. */
    public OpcaoPagamento opcaoDoEmpreendimento(Empreendimento empreendimento, int ordem, int prazoMeses) {
        OpcaoPagamento o = new OpcaoPagamento();
        o.setIncorporadora(empreendimento.getIncorporadora());
        o.setEmpreendimento(empreendimento);
        o.setOrdem((short) ordem);
        o.setPercentualEntrada(new BigDecimal("20.00"));
        o.setPercentualAto(BigDecimal.ZERO);
        o.setPrazoMeses((short) prazoMeses);
        return opcoes.saveAndFlush(o);
    }

    /** Imóvel com o valor informado (nulo = sem valor cadastrado). */
    public Imovel imovel(Empreendimento empreendimento, ImovelStatus status, BigDecimal valor) {
        Imovel i = new Imovel();
        i.setEmpreendimento(empreendimento);
        i.setIdentificacao(unico("Apto"));
        i.setStatus(status);
        i.setValor(valor);
        return imoveis.saveAndFlush(i);
    }

    /** Grava uma alteração feita no teste (ex.: tipo, percentual de comissão). */
    public Incorporadora salvar(Incorporadora incorporadora) {
        return incorporadoras.saveAndFlush(incorporadora);
    }

    /** Unidade com identificação e valor informados. */
    public Imovel unidade(Empreendimento empreendimento, String identificacao, ImovelStatus status, String valor) {
        Imovel i = new Imovel();
        i.setEmpreendimento(empreendimento);
        i.setIdentificacao(identificacao);
        i.setStatus(status);
        i.setValor(valor == null ? null : new BigDecimal(valor));
        return imoveis.saveAndFlush(i);
    }

    /**
     * Importação já lida pela IA, aguardando revisão, com uma linha por par
     * "identificação=valor" (identificação vazia = linha sem identificação).
     */
    public Importacao importacao(Incorporadora incorporadora, String... linhas) {
        Importacao imp = new Importacao();
        imp.setIncorporadora(incorporadora);
        imp.setArquivoNome("tabela.pdf");
        imp.setStatus(ImportacaoStatus.aguardando_revisao);
        imp = importacoes.saveAndFlush(imp);
        for (int i = 0; i < linhas.length; i++) {
            String[] partes = linhas[i].split("=");
            ImportacaoLinha l = new ImportacaoLinha();
            l.setImportacao(imp);
            l.setOrdem(i);
            l.setIdentificacao(partes[0].isEmpty() ? null : partes[0]);
            l.setValor(new BigDecimal(partes[1]));
            linhasImportacao.saveAndFlush(l);
        }
        return imp;
    }

    /** Uma linha da receita do checklist. Vendedor nulo = vale para todo negócio. Título único. */
    public ChecklistModelo modelo(String titulo, ChecklistAtor ator, online.trilha.api.incorporadora.IncorporadoraTipo vendedor,
                                  boolean ativo) {
        ChecklistModelo m = new ChecklistModelo();
        m.setEtapa("Etapa de teste");
        m.setEtapaOrdem(1);
        m.setOrdem(1);
        m.setTitulo(titulo);
        m.setAtor(ator);
        m.setTipo(ChecklistTipo.documento);
        m.setVendedor(vendedor);
        m.setAtivo(ativo);
        return modelos.saveAndFlush(m);
    }

    /** Troca o CPF de um comprador já gravado (para testes que precisam de um CPF válido). */
    public void trocarCpf(Comprador comprador, String cpf) {
        comprador.setCpf(cpf);
        compradores.saveAndFlush(comprador);
    }

    public void desativar(Incorporadora incorporadora) {
        incorporadora.setAtivo(false);
        incorporadoras.saveAndFlush(incorporadora);
    }

    private static String unico(String prefixo) {
        return prefixo + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
