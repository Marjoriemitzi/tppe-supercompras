<div align="center">
  <h1>🛒 SuperCompras</h1>
  <h3>Compras Coletivas de Supermercado</h3>
  <p><strong>FGA-0242 — Técnicas de Programação para Plataformas Emergentes (TPPE) • UnB / FCTE</strong></p>
</div>

<div align="center">

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![H2 Database](https://img.shields.io/badge/H2-2.3.232-004080?style=for-the-badge&logo=databricks&logoColor=white)
![JUnit](https://img.shields.io/badge/JUnit-4.13.2-25A162?style=for-the-badge&logo=junit5&logoColor=white)
![Disciplina](https://img.shields.io/badge/Disciplina-TPPE%20(FGA--0242)-4f46e5?style=for-the-badge)
![Status](https://img.shields.io/badge/Status-Concluído-16a34a?style=for-the-badge)

</div>

---

<div align="center">
  <h2>📑 Índice</h2>
</div>

- [📖 Sobre o Projeto](#-sobre-o-projeto)
- [🛠️ Tecnologias e Dependências](#️-tecnologias-e-dependências)
- [⚙️ Requisitos e Como Executar](#️-requisitos-e-como-executar)
- [📂 Estrutura do Repositório](#-estrutura-do-repositório)
- [🔄 Padrão de Processo e Commits](#-padrão-de-processo-e-commits)
- [📋 Documentação da Defesa](#-documentação-da-defesa)
- [👥 Integrantes do Grupo](#-integrantes-do-grupo)

---

<div align="center">
  <h2>📖 Sobre o Projeto</h2>
</div>

Transformação de um sistema legado de compras coletivas de supermercado em um sistema correto, testado, modular e defensivo, preservando integralmente a API pública congelada e aplicando três pilares principais:

- 🧪 **TDD (Test-Driven Development)** — desenvolvimento guiado por testes no ciclo **vermelho → verde → refatora**.
- 🧹 **Refatoração Contínua** — identificação de *code smells* do catálogo e aplicação de refatorações em passos pequenos, sempre com a suíte verde.
- 🛡️ **Programação Defensiva** — barricada de entrada, *fail fast*, pré-condições, asserções (`-ea`), exceções com contexto e `addSuppressed`, cópias defensivas e imutabilidade, `try-with-resources`, consultas SQL parametrizadas (`PreparedStatement`), transações atômicas e *logging* seguro.

---

<div align="center">
  <h2>🛠️ Tecnologias e Dependências</h2>
</div>

<div align="center">

![Java 17](https://img.shields.io/badge/JDK-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![H2](https://img.shields.io/badge/H2%20Em%20Memória-2.3.232-1E40AF?style=for-the-badge)
![JUnit 4](https://img.shields.io/badge/JUnit-4.13.2-25A162?style=for-the-badge)
![Hamcrest](https://img.shields.io/badge/Hamcrest%20Core-1.3-0F766E?style=for-the-badge)

</div>

| Componente | Versão | Observação |
| :--- | :--- | :--- |
| **Java (JDK)** | `17` | Compilação com `--release 17` e execução com `-ea` |
| **H2 Database** | `2.3.232` | `libs/h2-2.3.232.jar` (não versionado) |
| **JUnit** | `4.13.2` | `libs/junit-4.13.2.jar` (não versionado) |
| **Hamcrest Core** | `1.3` | `libs/hamcrest-core-1.3.jar` (não versionado) |

> ⚠️ **Importante:** os arquivos `.jar` em `libs/` são as **únicas bibliotecas permitidas** e **não devem ser commitados** (já estão listados no `.gitignore`).

---

<div align="center">
  <h2>⚙️ Requisitos e Como Executar</h2>
</div>

### 1. Clonar o repositório e baixar as dependências

```bash
git clone [https://github.com/Marjoriemitzi/tppe-supercompras.git](https://github.com/Marjoriemitzi/tppe-supercompras.git)
cd tppe-supercompras

curl -L -o libs/h2-2.3.232.jar [https://repo1.maven.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar](https://repo1.maven.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar)
curl -L -o libs/junit-4.13.2.jar [https://repo1.maven.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar](https://repo1.maven.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar)
curl -L -o libs/hamcrest-core-1.3.jar [https://repo1.maven.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar](https://repo1.maven.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar)
```

### 2. Compilar e rodar os testes (Linux / macOS)

```bash
./build.sh
./test.sh
```

### 3. Compilar e rodar os testes (Windows PowerShell)

No Windows, utilize `;` no *classpath* em vez de `:`:

```powershell
mkdir out\main, out\test -Force
$libs = (Get-ChildItem libs\*.jar).FullName -join ';'
javac --release 17 -encoding UTF-8 -d out\main (Get-ChildItem -Recurse -Filter *.java src\main\java).FullName
javac --release 17 -encoding UTF-8 -d out\test -cp "out\main;$libs" (Get-ChildItem -Recurse -Filter *.java src\test\java).FullName
$tests = Get-ChildItem -Recurse -Filter *Test.java src\test\java | ForEach-Object { "supercompras.$($_.BaseName)" }
java -ea "-Dfile.encoding=UTF-8" -cp "out\main;out\test;$libs" org.junit.runner.JUnitCore $tests
```

---

<div align="center">
  <h2>📂 Estrutura do Repositório</h2>
</div>

```text
tppe-supercompras/
├── src/
│   ├── main/java/supercompras/   # API congelada e módulos internos refatorados
│   └── test/java/supercompras/   # ContratoApiTest, dublês e suíte de testes TDD/ataque
├── libs/
│   └── LEIAME.txt                # Links oficiais das dependências (não commitar .jar)
├── build.sh                      # Compila código principal e testes (Java 17)
├── test.sh                       # Compila e executa todos os *Test com -ea
├── RELATORIO.md                  # Evidências de refatoração, TDD e defesas para a defesa
└── README.md
```

---

<div align="center">
  <h2>🔄 Padrão de Processo e Commits</h2>
</div>

- ✅ Manter `ContratoApiTest` compilando e **verde a cada commit** (a assinatura pública é congelada).
- 🔴➡️🟢➡️🔵 Evidenciar o ciclo TDD no histórico Git: commit `test:` (vermelho) antes de `feat:`/`fix:` (verde), seguido de `refactor:` isolado.
- 🤝 Em trabalho pareado, incluir `Co-authored-by: Nome <email>` na mensagem do commit.

| Prefixo | Finalidade |
| :--- | :--- |
| `test:` | Novos testes (caracterização, especificação TDD ou testes de ataque) |
| `feat:` / `fix:` | Implementação de regras de negócio ou correção de comportamento |
| `refactor:` | Melhoria estrutural sem alterar comportamento nem quebrar testes |
| `docs:` | Atualizações de documentação (`README.md`, `RELATORIO.md`) |

---

<div align="center">
  <h2>📋 Documentação da Defesa</h2>
</div>

O mapeamento verificável de *code smells*, refatorações aplicadas, ciclo TDD por regra (**RN-01 a RN-12**), técnicas defensivas, decisões do grupo e contribuições individuais está registrado em [**`RELATORIO.md`**](./RELATORIO.md).

---

<div align="center">
  <h2>👥 Integrantes do Grupo</h2>
</div>

### 🔹 Dupla 1 — Setup, Barricada e Logs

| Integrante | Matrícula | GitHub | Foco Principal |
| :--- | :--- | :--- | :--- |
| Marjorie Mitzi | `231039140` | [@Marjoriemitzi](https://github.com/Marjoriemitzi) | Setup, Dublês, Caracterização, RN-01 |
| Gabriela Dourado | `231026821` | [@gabrieladouradof](https://github.com/gabrieladouradof) | Barricada, RN-02, Logs seguros |

### 🔹 Dupla 2 — Lote, Cotação e Precisão Monetária

| Integrante | Matrícula | GitHub | Foco Principal |
| :--- | :--- | :--- | :--- |
| Dannyeclisson | `211061592` | [@Dannyeclisson](https://github.com/Dannyeclisson) | Lote (RN-03) e Cotação Hostil (RN-04) |
| Pedro | `190094320` | [@PedroSiq](https://github.com/PedroSiq) | Precisão Monetária (RN-05) e Desempate (RN-06) |

### 🔹 Dupla 3 — Rateio, Modelos e Fail-Over de Compra

| Integrante | Matrícula | GitHub | Foco Principal |
| :--- | :--- | :--- | :--- |
| Vinicius Castelo | `200062883` | [@Vini47](https://github.com/Vini47) | Rateio Maior Resto (RN-07) e Modelos (RN-09) |
| Sunamita Vitória | `221008697` | [@Sunamit](https://github.com/Sunamit) | Compra e Fail-Over (RN-08) |

### 🔹 Dupla 4 — Encerramento, Integração e Persistência JDBC

| Integrante | Matrícula | GitHub | Foco Principal |
| :--- | :--- | :--- | :--- |
| Jésus Gabriel Carvalho Ventura | `211062956` | [@xGabrielCv](https://github.com/xGabrielCv) | Encerramento da Rodada (RN-10) e Integração |
| Luiz Henrique Guimarães Soares | `222022144` | [@luizh-gsoares](https://github.com/luizh-gsoares) | JDBC, H2, Segurança e Robustez (RN-11, RN-12) |
