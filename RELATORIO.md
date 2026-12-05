# Relatório do grupo: Compras Coletivas de Supermercado

**Grupo:** _(nome do grupo)_
**Integrantes (8):** _(nome, matrícula, @usuário no Git)_

> Este relatório é o seu roteiro para a defesa oral. Preencha com **fatos verificáveis** (hashes de commit, nomes de testes). Ele não substitui o domínio individual do código.

## 1. Visão geral da arquitetura

_Em até 10 linhas: antes (o legado) e depois (suas classes e responsabilidades). Um diagrama simples é bem-vindo._

## 2. Code smells e refatorações

| # | Smell encontrado (nome do catálogo) | Onde estava | Refatoração aplicada (nome) | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | | | | | |
| RN-08 | Long Method + exceção engolida (`catch (Exception e) { e.printStackTrace(); }`) | `SistemaCompras.fecharRodada` (legado: compra só no vencedor, protocolo `null` seguia adiante) | Extract Class (`ServicoCompra`) + Replace Error Code with Exception (`CompraNaoRealizadaException`) | `ServicoCompraTest`, `SistemaComprasFailoverTest`, `EncerramentoRodadaTest` | `580861e`, `89325e8` |

## 3. TDD: regra por regra

| Regra | Teste(s) que a especificam | Commit vermelho (`test:`) | Commit verde (`feat:`/`fix:`) | Refatoração posterior |
|---|---|---|---|---|
| RN-01 | | | | |
| RN-02 | | | | |
| RN-03 | | | | |
| RN-04 | | | | |
| RN-05 | | | | |
| RN-06 | | | | |
| RN-07 | | | | |
| RN-08 | `ServicoCompraTest` (13 testes), `SistemaComprasFailoverTest` (3 testes) | `17ad6e1`, `51b46fb` | `580861e`, `89325e8` | — |
| RN-09 | | | | |
| RN-10 | | | | |
| RN-11 | | | | |
| RN-12 | | | | |

## 4. Defesas: técnica, lugar, ataque e teste

| Técnica defensiva | Onde foi aplicada | Problema que evita | Teste que ataca a defesa | Custo / efeito colateral |
|---|---|---|---|---|
| Barricada | | | | |
| Fail fast / pré-condição | | | | |
| Asserção | | | | |
| Exceção com contexto | | | | |
| Cópia defensiva / imutabilidade | | | | |
| `try-with-resources` | | | | |
| Consulta parametrizada | | | | |
| Log seguro | | | | |
| Cópia defensiva / imutabilidade (RN-08) | `ServicoCompra.comprar`: lote e preços entregues ao mercado como cópias imutáveis, preços só com SKUs do lote | Mercado hostil alterar lote/preços da rodada ou receber preços de SKUs fora do lote | `mapasEntreguesAoMercadoSaoImutaveis`, `entregaAoMercadoSomenteOsPrecosDosSkusDoLote`, `mercadoQueTentaAlterarOsMapasNaCompraNaoContaminaACompra` | Uma cópia por tentativa; mercado que tenta alterar o mapa recebe `UnsupportedOperationException` e é tratado como falha (fail-over) |
| Exceção com contexto (RN-08) | `ServicoCompra.comprar`: `SemCotacaoValidaException` (sem candidatos) e `CompraNaoRealizadaException` (todos falharam) | Rodada "concluída" com protocolo `null` (bug do legado) | `lancaSemCotacaoValidaQuandoNaoHaCandidatos`, `lancaCompraNaoRealizadaQuandoTodosFalhamTentandoCadaUmUmaVez` | Mensagem genérica, sem texto vindo do mercado (evita vazar dados externos) |
| Asserção (RN-08) | `SistemaCompras.cotacaoDaCompra`: o mercado que aceitou a compra tem que estar entre as cotações válidas | Montar pedidos com preço/frete de um mercado que não foi cotado | Coberto indiretamente por `SistemaComprasFailoverTest` | Nenhum em uso normal; só dispara se o código estiver errado |

## 5. Onde NÃO aplicamos defesa (e por quê)

_Defesa em excesso também é defeito. Cite pelo menos três lugares onde o grupo decidiu **não** validar ou **não** capturar algo, com a justificativa._

## 6. Decisões difíceis e divergências do grupo

_Pelo menos duas decisões em que houve discordância, as alternativas e o critério usado._

## 7. Limitações conhecidas

_O que o sistema ainda não protege. Honestidade vale ponto na defesa._

## 8. Quem fez o quê

| Integrante | Principais contribuições (commits, testes, partes do código) |
|---|---|
| | |
| Sunamita Vitória (@Sunamit) | RN-08: `ServicoCompra` + `ServicoCompraTest` (`17ad6e1`, `580861e`); fail-over integrado no `SistemaCompras` + `SistemaComprasFailoverTest` (`51b46fb`, `89325e8`); resolução do conflito da branch da Dupla 4 com a main (`3d799e1`) |