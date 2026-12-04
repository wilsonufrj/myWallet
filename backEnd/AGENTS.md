# Instruções gerais do projeto

## Escopo e tecnologias

O MyWallet é uma aplicação de organização financeira pessoal. Este arquivo orienta o desenvolvimento do backend, implementado em Java 17 com Spring Boot, Maven, Spring Data JPA, PostgreSQL, Flyway e MapStruct.

O código de produção fica em `src/main/java/br/project/mywallet`, os recursos e configurações em `src/main/resources` e os testes em `src/test/java/br/project/mywallet`.

## Pacote base e caminhos canônicos

O único pacote base do backend é `br.project.mywallet`. Criar classes de produção em `src/main/java/br/project/mywallet` e testes em `src/test/java/br/project/mywallet`, com as mesmas subpastas dos respectivos pacotes.

As declarações `package`, os imports e os caminhos físicos devem corresponder. Por exemplo, `br.project.mywallet.application.wallet.query` corresponde a `src/main/java/br/project/mywallet/application/wallet/query`.

Antes de criar classes ou diretórios, conferir o pacote de `MyWalletApplication` e reutilizar a árvore existente. Não recriar a estrutura anterior nem criar pacotes base paralelos a partir de exemplos antigos. As orientações da `.ia` devem seguir os caminhos desta seção. Ao alterar um pacote, atualizar também suas referências nas orientações e remover os diretórios anteriores apenas se estiverem vazios, preservando arquivos existentes.

## Direcionamento das implementações pela pasta `.ia`

A pasta `.ia/`, localizada na raiz do backend, centraliza os agentes e as skills que orientam as implementações do projeto. Toda implementação, correção ou refatoração deve começar pela consulta às instruções aplicáveis nessa pasta.

Antes de alterar código:

1. Consultar os agentes disponíveis em `.ia/agents/` e identificar as orientações correspondentes ao domínio, à camada e ao tipo de tarefa.
2. Consultar as skills disponíveis em `.ia/skills/`, lendo o `SKILL.md` de cada skill aplicável e os recursos necessários referenciados por ela.
3. Conduzir a implementação conforme as responsabilidades dos agentes e os procedimentos das skills selecionadas, respeitando a arquitetura e as regras deste `AGENTS.md`.
4. Executar as validações previstas para a tarefa e informar quais agentes e skills orientaram o trabalho.

Estrutura de referência:

```text
.ia/
├── agents/
│   └── <instrucoes-do-agente>.md
└── skills/
    └── <nome-da-skill>/
        └── SKILL.md
```

Os agentes e as skills devem complementar as instruções gerais deste arquivo. O código da aplicação permanece nas camadas de `src/main/java/br/project/mywallet`; `.ia/` armazena as orientações para sua implementação.

Se a pasta `.ia/` ou uma orientação aplicável ainda não existir, informar essa ausência e seguir as regras deste `AGENTS.md` e os padrões existentes do projeto, sem presumir instruções de agentes ou skills ausentes.

## Arquitetura e responsabilidades

A arquitetura do sistema está dividida em quatro diretórios principais:

- `application`: responsável pelos casos de uso de cada entidade do sistema e pela coordenação das operações da aplicação. Organiza consultas e ações por domínio, delegando as regras de negócio ao domínio.
- `domain`: núcleo do sistema. Define os modelos, comportamentos e regras que determinam como os domínios são criados, alterados e validados. As regras e invariantes de negócio devem permanecer nesta camada, sem depender de controllers ou detalhes de comunicação externa.
- `infrastructure`: responsável pela infraestrutura e pelas configurações técnicas da aplicação, incluindo persistência, acesso ao banco de dados, integrações externas e mapeamentos com MapStruct.
- `presentation`: responsável pela comunicação com o mundo exterior. Contém controllers, tratamento de erros e adaptação das entradas e saídas da API. Recebe as requisições, valida seu formato e aciona a camada `application`. As exceptions da aplicação devem ser adicionadas nessa camada também.

Controllers devem permanecer enxutos. Não implementar regras de negócio em controllers, mappers ou repositórios. Consultas e casos de uso coordenam as operações; o domínio concentra as regras de criação, alteração e validação de negócio; a infraestrutura fornece os recursos técnicos necessários.

## Estrutura obrigatória por domínio

Todo domínio do projeto deve possuir uma pasta com seu nome dentro de `application`. Dentro dela, são obrigatórias as pastas `query` e `usecase`:

```text
src/main/java/br/project/mywallet/
├── application/
│   └── <domain>/
│       ├── query/
│       └── usecase/
├── domain/
├── infrastructure/
└── presentation/
```

- `query`: contém as operações de consulta do domínio, como buscar por identificador, listar e filtrar. Consultas não devem alterar o estado de negócio.
- `usecase`: contém os casos de uso que executam ações sobre o domínio, como criar, atualizar e excluir, coordenando a execução e aplicando as regras definidas em `domain`.

Utilizar nomes de pacotes válidos em Java, em inglês, em letras minúsculas e consistentes com os domínios existentes, como `br.project.mywallet.application.wallet.query` e `br.project.mywallet.application.wallet.usecase`.

Toda nova implementação deve seguir obrigatoriamente essa estrutura e respeitar as responsabilidades de cada camada. Antes de implementar, identificar o domínio envolvido e a camada responsável por cada comportamento. A existência de código legado em `Service` e `ServiceImpl` não altera o padrão obrigatório para novas implementações. Evitar refatorações fora do escopo da tarefa.

## Convenções de código

- Usar inglês nos identificadores de código, pacotes, tabelas, colunas, rotas, campos JSON e enums. O pacote base é `br.project.mywallet`; os testes espelham esse pacote em `src/test/java/br/project/mywallet`.
- Toda entidade possui `id` numérico interno e `uuid` público gerado na criação. A API usa somente UUID em DTOs, rotas e referências a pais; nunca expor IDs numéricos. Seguir os detalhes de persistência e mapeamento da skill `criar-entidades-controllers`.
- Autenticação usa username e senha; a API financeira exige JWT Bearer e acesso limitado ao proprietário. Obter o usuário atual pela interface `CurrentUser` e seguir as regras de segurança da skill `criar-entidades-controllers`.
- Usar indentação de quatro espaços em Java.
- Usar PascalCase para classes e interfaces e camelCase para métodos, atributos e variáveis.
- Seguir as convenções existentes de nomenclatura, incluindo os padrões `INameService` e `INameRepository` quando aplicáveis.
- Manter a conversão entre entidades e DTOs nos mappers MapStruct.
- Preservar alterações existentes no diretório de trabalho que não façam parte da tarefa.
- Nunca versionar credenciais reais. Manter valores sensíveis e configurações específicas de ambiente fora dos arquivos compartilhados.

## Execução e validação

Executar os comandos a partir do diretório `backEnd`:

- `mvn spring-boot:run`: inicia a API com o perfil Spring ativo.
- `mvn test`: executa os testes com JUnit 5 e Mockito.
- `mvn clean package`: compila, executa os testes e gera o JAR.

O backend utiliza PostgreSQL, e as migrações Flyway ficam em `src/main/resources/db/migration`. Alterações de esquema devem ser registradas em migrações.

Os testes devem acompanhar a estrutura de pacotes em `src/test/java/br/project/mywallet`, com arquivos terminados em `Test.java`. Usar nomes de métodos que expressem o comportamento, como `findByUuid_WhenMissing_ShouldThrowException`. Simular as fronteiras de persistência com Mockito e cobrir sucesso, validação e recurso não encontrado quando aplicáveis. Toda correção de bug deve incluir um teste de regressão.

## Commits e pull requests

Usar commits focados no formato `<tipo>: <resumo imperativo>`, seguindo os prefixos existentes, como `feat:`, `hotfix:`, `refactor:` e `doc:`. As pull requests devem explicar a mudança e as validações executadas, vincular as issues relacionadas e destacar migrações de banco de dados ou alterações de perfil.
