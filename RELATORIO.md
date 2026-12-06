# Relatório do grupo: Compras Coletivas de Supermercado

**Grupo:** _(nome do grupo)_
**Integrantes (8):** _(nome, matrícula, @usuário no Git)_

- Gabriela Dourado França - 231026821 - @gabrieladouradof
- Vinicius Castelo - 200062883 - @Vini47
- Sunamita Vitória - 221008697 - @Sunamit

> Este relatório é o seu roteiro para a defesa oral. Preencha com **fatos verificáveis** (hashes de commit, nomes de testes). Ele não substitui o domínio individual do código.

## 1. Visão geral da arquitetura

_Em até 10 linhas: antes (o legado) e depois (suas classes e responsabilidades). Um diagrama simples é bem-vindo._

- **Barricada e Logs (Dupla 1 — RN-02 e LogSeguro):** `ValidadorEntrada` atua como barricada na entrada de `SistemaCompras.receberLista`, validando estrutura, limites, formato de SKU e criando cópia defensiva imutável antes de qualquer dado entrar no núcleo. `LogSeguro` centraliza os registros via `java.util.logging` com sanitização de quebras de linha e caracteres de controle, substituindo `System.out.println`.
- **Compra e Fail-Over (Dupla 3 — RN-08):** no legado, `fecharRodada` comprava só no mercado vencedor e engolia qualquer falha (`catch` + `printStackTrace`), seguindo com protocolo `null`. Agora `SistemaCompras` ordena as cotações válidas e delega a compra ao `ServicoCompra`, que tenta os mercados em ordem crescente, para no primeiro protocolo válido, nunca repete mercado, entrega lote e preços como cópias imutáveis (só SKUs do lote), deixa `Error` propagar e lança `SemCotacaoValidaException` / `CompraNaoRealizadaException` sem consumir as listas pendentes.
- **Fracionamento (Dupla 3 — RN-07):** `SistemaCompras.montarResultado` delega a `FracionamentoCompras`, os valores por SKU são repartidos pelo maior resto em centavos, o frete é proporcional ao subtotal e os totais são calculados sem `double`.
- **Valores e formato (Dupla 3 — RN-09):** `Pedido` normaliza valores monetários para escala 2 e gera o identificador como protocolo e comprador, `ResultadoRodada` normaliza o total e entrega pedidos em lista imutável.

## 2. Code smells e refatorações

| # | Smell encontrado (nome do catálogo) | Onde estava | Refatoração aplicada (nome) | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Saída direta em console com dados brutos (`System.out.println`) / risco de log forging | `SistemaCompras.receberLista` | *Extract Class* (`LogSeguro` com `java.util.logging` e sanitização) | `LogSeguroTest`, `ContratoApiTest` | `8d1ab13` |
| 2 | Falta de barricada e acoplamento de validação na fachada | `SistemaCompras.receberLista` | *Extract Method / Move Method* para `ValidadorEntrada.validarECopiarLista` | `ListaComprasRN02Test`, `ContratoApiTest` | `8107099` |
| 3 | Long Method + exceção engolida (`catch (Exception e) { e.printStackTrace(); }`) | `SistemaCompras.fecharRodada` (legado: compra só no vencedor, protocolo `null` seguia adiante) | Extract Class (`ServicoCompra`) + Replace Error Code with Exception (`CompraNaoRealizadaException`) | `ServicoCompraTest`, `SistemaComprasFailoverTest`, `EncerramentoRodadaTest` | `580861e`, `89325e8` |
| 4 | Método longo misturando fracionamento, precisão monetária e criação de pedidos | `SistemaCompras.montarResultado` | *Extract Class* (`FracionamentoCompras`) e *Extract Method* (`montarPedidos`) | `FracionamentoMaiorRestoRN07Test` | `17a28bb`, `d4450dd` |
| 5 | Uso de `double` e conversões em `long` para dinheiro | Cálculo de fracionamento, frete e totais | *Replace Primitive with BigInteger/BigDecimal* e normalização `HALF_EVEN` | `FracionamentoMaiorRestoRN07Test`, `ValoresFormatoResultadoRN09Test` | `4132e77`, `04d1cd8`, `bedeaf4` |

## 3. TDD: regra por regra

| Regra | Teste(s) que a especificam | Commit vermelho (`test:`) | Commit verde (`feat:`/`fix:`) | Refatoração posterior |
|---|---|---|---|---|
| RN-01 | | | | |
| RN-02 | `ListaComprasRN02Test` (11 testes: limites, SKU, quantidade, duplicidade, atomicidade e ataques) e `LogSeguroTest` (2 testes) | `2d57f52`, `7de59c1` | `8d1ab13`, `8107099` | — |
| RN-03 | | | | |
| RN-04 | | | | |
| RN-05 | | | | |
| RN-06 | | | | |
| RN-07 | `FracionamentoMaiorRestoRN07Test` (maior resto, pesos altos, vários SKUs e empate do frete) e `SistemaComprasCaracterizacaoTest` | `fe0edab`, `cb89215`, `e17d423`, `3b66153` | `17a28bb`, `27d2865`, `4132e77`, `04d1cd8` | `d4450dd`, `27528e9`, `526b7be` |
| RN-08 | `ServicoCompraTest` (13 testes), `SistemaComprasFailoverTest` (3 testes) | `17ad6e1`, `51b46fb` | `580861e`, `89325e8` | — |
| RN-09 | `ValoresFormatoResultadoRN09Test` (ordem, identidade, escala 2, somas e resultado imutável) | `8e28f52` | `bedeaf4` | — |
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
| Cópia defensiva / imutabilidade (RN-08) | `ServicoCompra.comprar`: lote e preços entregues ao mercado como cópias imutáveis, preços só com SKUs do lote | Mercado hostil alterar lote/preços da rodada ou receber preços de SKUs fora do lote | `mapasEntreguesAoMercadoSaoImutaveis`, `entregaAoMercadoSomenteOsPrecosDosSkusDoLote`, `mercadoQueTentaAlterarOsMapasNaCompraNaoContaminaACompra` | Uma cópia por tentativa; mercado que tenta alterar o mapa recebe `UnsupportedOperationException` e é tratado como falha (fail-over) |
| Exceção com contexto (RN-08) | `ServicoCompra.comprar`: `SemCotacaoValidaException` (sem candidatos) e `CompraNaoRealizadaException` (todos falharam) | Rodada "concluída" com protocolo `null` (bug do legado) | `lancaSemCotacaoValidaQuandoNaoHaCandidatos`, `lancaCompraNaoRealizadaQuandoTodosFalhamTentandoCadaUmUmaVez` | Mensagem genérica, sem texto vindo do mercado (evita vazar dados externos) |
| Asserção (RN-08) | `SistemaCompras.cotacaoDaCompra`: o mercado que aceitou a compra tem que estar entre as cotações válidas | Montar pedidos com preço/frete de um mercado que não foi cotado | Coberto indiretamente por `SistemaComprasFailoverTest` | Nenhum em uso normal; só dispara se o código estiver errado |
| Precisão monetária / tipos fortes (RN-07) | `FracionamentoCompras` usa `BigInteger` em centavos e `BigDecimal` com `HALF_EVEN` para conversões | Evita erros de ponto flutuante, overflow em `T × peso / S` e perda de centavos | `FracionamentoMaiorRestoRN07Test` (`deveRepartirLinhaGrandeSemEstouroAritmetico`, `deveRepartirLinhaComCentavosAcimaDoLimiteLong`) | Uso de objetos aritméticos maiores por operação, compensado pela precisão binária exata exigida pelo enunciado |
| Cópia defensiva / imutabilidade (RN-09) | `Pedido.congelar`, `PedidoRepositorioJdbc.mapearPedido` e `ResultadoRodada.getPedidos` protegem objetos e coleções expostos | Impede alteração externa de pedidos, itens e valores após serem confirmados ou recuperados | `PedidoRepositorioJdbcTest` (`deveRetornarColecoesImutaveisEEscalaMonetariaDoisNaBusca`) e `ValoresFormatoResultadoRN09Test` | Pedidos em construção continuam mutáveis internamente, a fronteira externa recebe cópias/coleções protegidas |

## 5. Onde NÃO aplicamos defesa (e por quê)

_Defesa em excesso também é defeito. Cite pelo menos três lugares onde o grupo decidiu **não** validar ou **não** capturar algo, com a justificativa._

- **Dentro dos métodos internos após `ValidadorEntrada`:** não revalidamos formato de SKU ou faixa de quantidade nas etapas seguintes da rodada, pois `ValidadorEntrada` atua como barricada e entrega um mapa imutável já validado.
- **`Error` na compra (RN-08):** `ServicoCompra` captura apenas `MercadoIndisponivelException` e `RuntimeException`; `Error` (ex.: `OutOfMemoryError`) propaga sem tentar outro mercado, porque indica falha da JVM e não um mercado defeituoso — engoli-lo mascararia uma falha grave. Teste: `propagaErrorSemTentarOutroMercado`.
- **Preços na compra (RN-08):** `ServicoCompra` não revalida preço mínimo nem SKUs faltantes, pois só recebe cotações que já passaram pela validação da RN-04 (`coletarCotacao`). Ele apenas filtra e congela o mapa antes de entregar ao mercado.

## 6. Decisões difíceis e divergências do grupo

_Pelo menos duas decisões em que houve discordância, as alternativas e o critério usado._

- **Integrar o fail-over antes da RN-05/06 (RN-08):** a alternativa era esperar a ordenação definitiva (total em `BigDecimal` + desempate por nome). Decidimos integrar já usando o critério existente (menor subtotal), isolando a ordenação no método `ordenarPorMenorSubtotal`. Critério: não bloquear a entrega e deixar um único ponto de troca para a RN-05/06, sem alterar o fail-over.
- **Merge vs. rebase ao atualizar branches com a main:** a branch da Dupla 4 saiu de uma main antiga e conflitou no `SistemaCompras`. Optamos por `git merge origin/main` (commit `3d799e1`) em vez de rebase, mantendo a estrutura da Dupla 4 e o código já integrado (RN-01, RN-03, RN-04, RN-08). Critério: rebase reescreveria os hashes dos commits `test:`/`feat:`, que são a evidência de TDD deste relatório.

## 7. Limitações conhecidas

_O que o sistema ainda não protege. Honestidade vale ponto na defesa._

- `SistemaCompras.receberLista` protege contra mutação do mapa e contra duplicidade na mesma rodada, mas não implementa controle de concorrência (*thread-safety*) caso múltiplas threads enviem listas simultaneamente.
- **Ordem do fail-over (RN-08):** enquanto a RN-05/06 não for integrada, as cotações são ordenadas pelo subtotal em `double`, sem incluir o frete e sem desempate por nome do mercado.
- **Mercado repetido (RN-08):** o `ServicoCompra` identifica "o mesmo mercado" pela instância do objeto; dois objetos diferentes com o mesmo `nome()` seriam tratados como mercados distintos.

## 8. Quem fez o quê

| Integrante | Principais contribuições (commits, testes, partes do código) |
|---|---|
| Gabriela Dourado França | `LogSeguro` e `LogSeguroTest` (`2d57f52`, `8d1ab13`); testes TDD e de ataque da RN-02 (`ListaComprasRN02Test`, `7de59c1`); barricada `ValidadorEntrada.validarECopiarLista` com cópia defensiva e bloqueio de duplicidade em `SistemaCompras.receberLista` (`8107099`). |
| Sunamita Vitória (@Sunamit) | RN-08: `ServicoCompra` + `ServicoCompraTest` (`17ad6e1`, `580861e`); fail-over integrado no `SistemaCompras` + `SistemaComprasFailoverTest` (`51b46fb`, `89325e8`); resolução do conflito da branch da Dupla 4 com a main (`3d799e1`) |
| Vinicius Castelo (@Vini47) | RN-07: `FracionamentoCompras` com maior resto, divisão proporcional do frete, precisão `BigInteger`/`HALF_EVEN` e testes `FracionamentoMaiorRestoRN07Test`, commits `fe0edab`, `17a28bb`, `cb89215`, `4132e77`, `d4450dd`, `27528e9`, `526b7be`. RN-09: normalização escala 2 em `Pedido` e `ResultadoRodada`, identidade e testes `ValoresFormatoResultadoRN09Test`, commits `8e28f52`, `bedeaf4`. |