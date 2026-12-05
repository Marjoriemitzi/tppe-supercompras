# Relatório do grupo: Compras Coletivas de Supermercado

**Grupo:** _(nome do grupo)_
**Integrantes (8):** _(nome, matrícula, @usuário no Git)_

Gsbriela Dourado França - 231026821

> Este relatório é o seu roteiro para a defesa oral. Preencha com **fatos verificáveis** (hashes de commit, nomes de testes). Ele não substitui o domínio individual do código.

## 1. Visão geral da arquitetura

_Em até 10 linhas: antes (o legado) e depois (suas classes e responsabilidades). Um diagrama simples é bem-vindo._

- **Barricada e Logs (Dupla 1 — RN-02 e LogSeguro):** `ValidadorEntrada` atua como barricada na entrada de `SistemaCompras.receberLista`, validando estrutura, limites, formato de SKU e criando cópia defensiva imutável antes de qualquer dado entrar no núcleo. `LogSeguro` centraliza os registros via `java.util.logging` com sanitização de quebras de linha e caracteres de controle, substituindo `System.out.println`.

## 2. Code smells e refatorações

| # | Smell encontrado (nome do catálogo) | Onde estava | Refatoração aplicada (nome) | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Saída direta em console com dados brutos (`System.out.println`) / risco de log forging | `SistemaCompras.receberLista` | *Extract Class* (`LogSeguro` com `java.util.logging` e sanitização) | `LogSeguroTest`, `ContratoApiTest` | `8d1ab13` |
| 2 | Falta de barricada e acoplamento de validação na fachada | `SistemaCompras.receberLista` | *Extract Method / Move Method* para `ValidadorEntrada.validarECopiarLista` | `ListaComprasRN02Test`, `ContratoApiTest` | `8107099` |

## 3. TDD: regra por regra

| Regra | Teste(s) que a especificam | Commit vermelho (`test:`) | Commit verde (`feat:`/`fix:`) | Refatoração posterior |
|---|---|---|---|---|
| RN-01 | | | | |
| RN-02 | `ListaComprasRN02Test` (11 testes: limites, SKU, quantidade, duplicidade, atomicidade e ataques) e `LogSeguroTest` (2 testes) | `2d57f52`, `7de59c1` | `8d1ab13`, `8107099` | — |
| RN-03 | | | | |
| RN-04 | | | | |
| RN-05 | | | | |
| RN-06 | | | | |
| RN-07 | | | | |
| RN-08 | | | | |
| RN-09 | | | | |
| RN-10 | | | | |
| RN-11 | | | | |
| RN-12 | | | | |

## 4. Defesas: técnica, lugar, ataque e teste

| Técnica defensiva | Onde foi aplicada | Problema que evita | Teste que ataca a defesa | Custo / efeito colateral |
|---|---|---|---|---|
| Barricada | `ValidadorEntrada.validarECopiarLista` chamado em `SistemaCompras.receberLista` | Entrada de mapas nulos, vazios, acima de 20 itens, SKUs inválidos ou quantidades fora de `[1, 999]` no núcleo | `ListaComprasRN02Test` (`deveRejeitarMapaNulo`, `deveRejeitarMapaComMaisDe20Itens`, `deveRejeitarSkuForaDoPadraoAscii`, `deveRejeitarQuantidadeMenorQue1OuMaiorQue999`) | Validação linear $O(n)$ (limitada a 20 itens) a cada lista recebida |
| Fail fast / pré-condição | `SistemaCompras.receberLista` (bloqueio de comprador duplicado antes de alterar estado) | Sobrescrita silenciosa de lista de um comprador na mesma rodada ou estado parcial após erro | `ListaComprasRN02Test` (`deveRejeitarSegundaListaDoMesmoCompradorNaMesmaRodada`, `falhaNaValidacaoNaoDeveDeixarRastroECompradorContinuaLivre`) | Rejeita imediatamente com `EntradaInvalidaException` sem alterar o mapa interno |
| Asserção | | | | |
| Exceção com contexto | `ValidadorEntrada.rejeitar` e `SistemaCompras.receberLista` | Falhas silenciosas ou vazamento da entrada bruta/maliciosa na mensagem da exceção | `ListaComprasRN02Test` (`assertRejeitaComLogSeguro`) | Mensagens genéricas intencionais (não expõem o valor rejeitado) |
| Cópia defensiva / imutabilidade | `ValidadorEntrada.validarECopiarLista` (leitura única para `LinkedHashMap` + `Collections.unmodifiableMap`) | Mutação posterior do mapa pelo chamador (TOCTOU) e ataque de `Map` malicioso que muda valores entre leituras | `ListaComprasRN02Test` (`ataqueMutacaoPosteriorNoMapaNaoDeveAlterarListaGuardada`, `ataqueMapaMaliciosoQueMudaValoresEntreLeiturasNaoDeveBurlarValidacao`) | Alocação de um novo mapa (até 20 entradas) por lista aceita |
| `try-with-resources` | | | | |
| Consulta parametrizada | | | | |
| Log seguro | `LogSeguro.aviso` (`java.util.logging`, nível `WARNING`, sanitização de `\r`, `\n` e caracteres de controle) | Log forging (injeção de linhas falsas no log) e exposição de entradas brutas rejeitadas | `LogSeguroTest` (`deveSanitizarQuebrasDeLinhaECaracteresDeControle`, `deveRegistrarAvisoEmNivelWarningNoLoggerRaiz`) | Substituição de caracteres de controle por espaço, removendo formatação multilinha |

## 5. Onde NÃO aplicamos defesa (e por quê)

_Defesa em excesso também é defeito. Cite pelo menos três lugares onde o grupo decidiu **não** validar ou **não** capturar algo, com a justificativa._

- **Dentro dos métodos internos após `ValidadorEntrada`:** não revalidamos formato de SKU ou faixa de quantidade nas etapas seguintes da rodada, pois `ValidadorEntrada` atua como barricada e entrega um mapa imutável já validado.

## 6. Decisões difíceis e divergências do grupo

_Pelo menos duas decisões em que houve discordância, as alternativas e o critério usado._

## 7. Limitações conhecidas

_O que o sistema ainda não protege. Honestidade vale ponto na defesa._

- `SistemaCompras.receberLista` protege contra mutação do mapa e contra duplicidade na mesma rodada, mas não implementa controle de concorrência (*thread-safety*) caso múltiplas threads enviem listas simultaneamente.

## 8. Quem fez o quê

| Integrante | Principais contribuições (commits, testes, partes do código) |
|---|---|
| Gabriela Dourado França | `LogSeguro` e `LogSeguroTest` (`2d57f52`, `8d1ab13`); testes TDD e de ataque da RN-02 (`ListaComprasRN02Test`, `7de59c1`); barricada `ValidadorEntrada.validarECopiarLista` com cópia defensiva e bloqueio de duplicidade em `SistemaCompras.receberLista` (`8107099`). |