package online.trilha.api.negocio;

import online.trilha.api.infra.acesso.RecorteDeAcesso;

/**
 * Como quem está logado participa de um negócio que ele enxerga. Decide o que
 * cada um vê do comprador, da comissão e dos arquivos do fechamento.
 *
 * corretor = participa sem ser o principal (divide a comissão): acompanha, não mexe.
 */
public enum PapelNoNegocio {
    admin, vendedor, corretor_principal, corretor;

    /** Só vale para um negócio que o recorte já enxerga (NegocioService.visivel). */
    public static PapelNoNegocio de(RecorteDeAcesso recorte, Negocio n) {
        if (recorte.admin()) return admin;
        if (n.getIncorporadora().getId().equals(recorte.incorporadoraPropria())) return vendedor;
        if (n.getParceiro() != null && n.getParceiro().getId().equals(recorte.parceiroProprio())) {
            return corretor_principal;
        }
        return corretor;
    }
}
