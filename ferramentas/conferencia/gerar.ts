/**
 * Gera as tabelas de conferência da calculadora de condição a partir do
 * PRÓPRIO código do painel (lib/pagamento.ts e lib/trilha.ts do mvp-inc).
 * O CalculadoraDeCondicaoTest exige que o Java dê o mesmo centavo em tudo.
 *
 * Para gerar de novo (ex.: o painel mudou a conta):
 *   1. copie mvp-inc/src/lib/pagamento.ts e mvp-inc/src/lib/trilha.ts para esta pasta;
 *   2. em pagamento.ts, troque "@/lib/trilha" por "./trilha.ts";
 *   3. node --experimental-strip-types gerar.ts   (Node 22 ou mais novo);
 *   4. mova condicao.csv e divisao-comissao.csv para src/test/resources/conferencia.
 * As cópias do painel não ficam no repositório.
 */
import { calcularCondicao, dividirComissao } from "./pagamento.ts";
import { writeFileSync } from "node:fs";

const f = (n: number) => n.toFixed(2);
let seed = 20261201;
const rnd = () => { seed = (seed * 1103515245 + 12345) % 2147483648; return seed / 2147483648; };

const valores = [150000, 296000, 296001.99, 300000, 450000.5, 500000, 600000, 987654.32, 1234567.89, 2500000];
for (let i = 0; i < 10; i++) valores.push(Math.round(80000_00 + rnd() * 4_000_000_00) / 100);
const entradas = [10, 20, 30, 12.5];
const atos = [0, 5, 10];
const prazos = [12, 13, 24, 25, 36];
const comissoes = [6, 4.5, 8, 30];

const linhas = ["valor;entrada_pct;ato_pct;prazo;comissao_pct;base;entrada;ato;total_na_trilha;saldo_financiar;gestao;parcela;primeira_parcela;tem_sobra;comissao_total;comissao_mensal;incorporadora_na_trilha;incorporadora_mensal;incorporadora_total;comissao_cabe"];
const divisao = ["valor;entrada_pct;ato_pct;prazo;comissao_pct;pontos;totais;mensais;trilha_pontos;trilha_total;trilha_mensal;cabe"];
const fatiasCasos = [[6], [3.6, 2.4], [3, 2], [2.5], [4, 3], [1.1, 1.1, 1.1], [4.5]];
let n = 0;
for (const v of valores) for (const e of entradas) for (const a of atos) for (const p of prazos) for (const c of comissoes) {
  if (a > e) continue;
  const r = calcularCondicao(v, { ordem: 1, percentual_entrada: e, percentual_ato: a, prazo_meses: p }, c)!;
  linhas.push([v, e, a, p, c, f(r.base), f(r.entrada), f(r.ato), f(r.totalNaTrilha), f(r.saldoFinanciar), f(r.gestao),
    f(r.parcela), f(r.primeiraParcela), r.temSobra, f(r.comissaoTotal), f(r.comissaoMensal), f(r.incorporadoraNaTrilha),
    f(r.incorporadoraMensal), f(r.incorporadoraTotal), r.comissaoCabe].join(";"));
  if (n++ % 7 === 0) {
    const fatias = fatiasCasos[n % fatiasCasos.length];
    const d = dividirComissao(r, fatias.map((pt, i) => ({ parceiroId: String(i), nome: "c" + i, pontos: pt })));
    divisao.push([v, e, a, p, c, fatias.join("|"), d.corretores.map((x) => f(x.total)).join("|"),
      d.corretores.map((x) => f(x.mensal)).join("|"), d.trilha.pontos, f(d.trilha.total), f(d.trilha.mensal), d.cabe].join(";"));
  }
}
writeFileSync("condicao.csv", linhas.join("\n") + "\n");
writeFileSync("divisao-comissao.csv", divisao.join("\n") + "\n");
console.log(linhas.length - 1, "condicoes;", divisao.length - 1, "divisoes");
