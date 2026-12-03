# SuperCompras — Compras Coletivas de Supermercado

Trabalho prático da disciplina **FGA-0242 — Técnicas de Programação para Plataformas Emergentes (TPPE)** da Universidade de Brasília (UnB / FCTE).

## Sobre o Projeto
Transformação de um sistema legado de compras coletivas de supermercado em um sistema correto, testado, bem estruturado e defensivo, aplicando:
- **TDD** (ciclo vermelho → verde → refatora);
- **Refatoração** (catálogo de *code smells* e operações em passos pequenos);
- **Programação Defensiva** (barricada, *fail fast*, pré-condições, asserções, exceções com contexto, cópias defensivas, `try-with-resources`, consultas parametrizadas, sanitização e *logging* seguro).

## Integrantes do Grupo (8)
| Dupla | Integrante | Matrícula | GitHub | Foco Principal |
| :--- | :--- | :--- | :--- | :--- |
| Dupla 1 | Marjorie Mitzi | *(preencher)* | [@Marjoriemitzi](https://github.com/Marjoriemitzi) | Setup, Dublês, Caracterização, RN-01 |
| Dupla 1 | Gabriela | *(preencher)* | *@usuario* | Barricada, RN-02, Logs seguros |
| Dupla 2 | Dannyeclisson | 211061592 | [@Dannyeclisson](https://github.com/Dannyeclisson) | Lote (RN-03) e Cotação Hostil (RN-04) |
| Dupla 2 | Pedro | *(preencher)* | *@usuario* | Precisão Monetária (RN-05) e Desempate (RN-06) |
| Dupla 3 | Vinicius Castelo | 200062883 | [@Vini47](https://github.com/Vini47) | Rateio Maior Resto (RN-07) e Modelos (RN-09) |
| Dupla 3 | *(Integrante 6)* | *(preencher)* | *@usuario* | Compra e Fail-Over (RN-08) |
| Dupla 4 | *(Integrante 7)* | *(preencher)* | *@usuario* | Encerramento da Rodada (RN-10) e Integração |
| Dupla 4 | *(Integrante 8)* | *(preencher)* | *@usuario* | JDBC, H2, Segurança e Robustez (RN-11, RN-12) |

## Requisitos e Configuração
- **Java 17** (`javac` e `java` na versão 17)
- **Bibliotecas permitidas** (baixadas localmente em `libs/`, **não versionadas**):
  - `h2-2.3.232.jar`
  - `junit-4.13.2.jar`
  - `hamcrest-core-1.3.jar`

### Como baixar as dependências e rodar os testes (Linux/macOS)
```bash
git clone [https://github.com/Marjoriemitzi/tppe-supercompras.git](https://github.com/Marjoriemitzi/tppe-supercompras.git)
cd tppe-supercompras

curl -L -o libs/h2-2.3.232.jar [https://repo1.maven.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar](https://repo1.maven.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar)
curl -L -o libs/junit-4.13.2.jar [https://repo1.maven.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar](https://repo1.maven.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar)
curl -L -o libs/hamcrest-core-1.3.jar [https://repo1.maven.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar](https://repo1.maven.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar)

./test.sh
```

> **Windows:** utilize os comandos manuais com `javac` e `java -ea` substituindo `:` por `;` no classpath (conforme `build.sh` e `test.sh`).

## Estrutura do Repositório
```text
├── src/
│   ├── main/java/supercompras/   # Código-fonte (API congelada + classes auxiliares)
│   └── test/java/supercompras/   # ContratoApiTest, dublês e suíte de testes
├── libs/LEIAME.txt               # Links das dependências (não commitar .jar)
├── build.sh                      # Compila main e test (Java 17)
├── test.sh                       # Compila e executa todos os *Test com -ea
└── RELATORIO.md                  # Evidências de refatoração, TDD e defesas
```

## Padrão de Processo e Commits
- Sempre manter o `ContratoApiTest` verde a cada commit.
- Ciclo TDD visível no histórico: commit `test:` (vermelho) antes do commit `feat:`/`fix:` (verde).
- Prefixos de commit:
  - `test:` — novos testes (caracterização, TDD ou testes de ataque)
  - `feat:` / `fix:` — implementação de regras ou correção de comportamento
  - `refactor:` — melhoria estrutural sem alterar comportamento nem testes
  - `docs:` — documentação (`README.md`, `RELATORIO.md`)
- Em pareamento, incluir `Co-authored-by: Nome <email>` na mensagem do commit.

## Documentação da Defesa
O mapeamento completo de *code smells*, refatorações, ciclo TDD por regra (RN-01 a RN-12), técnicas defensivas e decisões do grupo está documentado em [`RELATORIO.md`](./RELATORIO.md).
