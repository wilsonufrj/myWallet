---
name: criar-entidades-controllers
description: Criar ou alterar entidades JPA e controllers REST no backend MyWallet, conectando DTOs, mappers, consultas, casos de uso e migrações conforme a arquitetura do projeto. Usar para implementar modelos persistidos ou endpoints; não usar para tarefas exclusivas de frontend.
---

# Criar entidades e controllers no MyWallet

Implementar somente o modelo ou os endpoints solicitados, com as dependências
necessárias para entregar o fluxo funcional. Uma solicitação de entidade não
implica criar um CRUD público; uma solicitação de controller não implica criar
outra tabela.

## Consultar antes de implementar

- Ler o [AGENTS.md](../../../AGENTS.md) e as instruções aplicáveis em `.ia/agents`
  e `.ia/skills`. Informar se não houver orientação adicional disponível.
- Inspecionar o estado do diretório de trabalho e preservar alterações alheias
  à tarefa. Consultar o código atual antes de copiar exemplos desta skill.
- Aplicar a seção de pacote base e caminhos canônicos do `AGENTS.md` ao
  definir os diretórios e conferir a correspondência entre caminhos,
  declarações `package` e imports.
- Identificar domínio, campos, invariantes, relacionamentos e operações pedidos.
  Resolver detalhes pelos padrões existentes; pedir esclarecimento apenas quando
  faltar uma decisão que afete o comportamento ou o contrato.

O projeto usa Java 17, Spring Boot, Jakarta Persistence, Spring Data JPA,
PostgreSQL, Flyway e MapStruct. Os caminhos abaixo partem da raiz do backend,
com o pacote base `br.project.mywallet` em `src/main/java/br/project/mywallet`.
Os testes espelham esse pacote em `src/test/java/br/project/mywallet`.
Usar nomes em inglês nos identificadores de código e no contrato da API.
Ao renomear pacotes, mover os arquivos, atualizar declarações e imports e
remover as pastas antigas somente quando estiverem vazias. Conferir o pacote
da classe `MyWalletApplication` antes de criar diretórios; não criar uma árvore
paralela com base em exemplos desatualizados.

| Responsabilidade | Local |
| --- | --- |
| Entidade e regras de negócio | `domain/model/<Entity>.java` |
| Enum de domínio | `domain/enums/<Enum>.java` |
| DTOs, conforme a organização atual | `application/dto/<Entity>DTO.java` |
| Consultas sem alteração de estado | `application/<domain>/query/<Entity>Query.java` |
| Criação, atualização e exclusão | `application/<domain>/usecase/<Entity>UseCase.java` |
| Repositório JPA | `infrastructure/persistence/I<Entity>Repository.java` |
| Conversão MapStruct | `infrastructure/mappers/<Entity>Mapper.java` |
| Controller REST | `presentation/controller/<Entity>Controller.java` |
| Exceções da aplicação | `presentation/exception/` |

Os caminhos da tabela são relativos a `src/main/java/br/project/mywallet`;
substituir `<domain>` e `<Entity>` por nomes em inglês.

Cada domínio em `application` deve possuir `query` e `usecase`; manter pacotes em letras minúsculas,
indentação Java de quatro espaços e injeção de dependências por construtor.

## Entidades e persistência
3. Mapear `@Entity`, `@Table`, identificador e colunas conforme o esquema. O
   padrão atual usa `Long` com `GenerationType.IDENTITY`; verificar a
   compatibilidade dos tipos Java/SQL ao criar ou alterar colunas.
4. Declarar a chave estrangeira no lado proprietário e usar `mappedBy` no lado
   inverso. Manter ambos os lados coerentes quando o fluxo manipular coleções.
   Usar cascata e `orphanRemoval` apenas quando o filho acompanhar o ciclo de
   vida do pai; não propagar exclusão de um filho para um pai compartilhado.
5. Persistir enums com `@Enumerated(EnumType.STRING)`. Manter nulabilidade e
   limites das colunas coerentes com os campos e as validações. Evitar métodos
   `toString`, `equals` ou `hashCode` que percorram relações bidirecionais.
6. Colocar invariantes e validações de negócio no domínio, seguindo o padrão
   `validate()` e `DomainValidation` quando aplicável. DTOs e controllers tratam
   formato de entrada; mappers e repositórios não decidem regras de negócio.
7. Para alterações de esquema, adicionar a próxima migração versionada em
   `src/main/resources/db/migration`. Não editar migrações já aplicadas. Quando
   houver conversão de dados, preservar referências e detectar valores
   incompatíveis antes de remover colunas ou tabelas.

## Identificadores internos e públicos

- Toda entidade deve ter `id` numérico interno (`Long`, `IDENTITY`) e `uuid`
  público (`java.util.UUID`). Manter chaves estrangeiras numéricas no banco.
- Seguir o padrão das entidades existentes: inicializar `uuid` com
  `UUID.randomUUID()` na criação da instância, mapear a coluna com
  `nullable = false`, `unique = true` e `updatable = false`, e expor somente
  `getUuid()`, sem setter público. Não copiar o UUID de um cliente.
- Incluir `uuid UUID NOT NULL DEFAULT gen_random_uuid()` e uma constraint
  `UNIQUE` na migração da tabela. O default atende inserts SQL e cargas de
  exemplo; as criações via aplicação já devem possuir o UUID antes de salvar.
- DTOs devem conter `UUID uuid` e não possuir `id` numérico, inclusive em
  referências a pais e coleções aninhadas. Marcar o getter do ID interno da
  entidade com `@JsonIgnore` como proteção adicional de serialização.
- Nos mappers MapStruct, ignorar explicitamente `id` e `uuid` em `toEntity`.
  Na resposta, mapear o UUID persistido. Na atualização, carregar a entidade
  existente pelo UUID e preservar ambos os identificadores.
- Receber UUID nas URLs (`/{uuid}`), consultas e casos de uso públicos. Usar
  `findByUuid(UUID uuid)` no repositório; a chave do `JpaRepository` permanece
  `Long`. Resolver relacionamentos pelo UUID do pai enviado no DTO.
- Validar em testes geração automática, unicidade e obrigatoriedade no banco,
  UUID estável após atualização, descarte de UUID enviado na criação e ausência
  de IDs numéricos em toda a resposta JSON. UUID inválido retorna 400 e UUID
  válido inexistente retorna 404.

## Consultas, casos de uso e mappers

- Usar `@Transactional(readOnly = true)` nas consultas e `@Transactional` nas
  operações de escrita. Converter relações necessárias em DTOs dentro da
  transação, sem depender de sessão JPA aberta durante a serialização HTTP.
- Resolver pais existentes pelo UUID antes de salvar filhos. Usar
  `presentation.exception.ResourceNotFoundException` para recursos ausentes.
  Não confiar em entidades aninhadas enviadas pelo cliente como registros
  persistidos, nem cadastrar pais implicitamente.
- Na criação, gerar um novo UUID na entidade e deixar o ID interno para o
  banco. Na atualização, carregar a entidade existente pelo UUID e alterar somente
  os campos permitidos, preservando identidade e relacionamentos não alterados.
- Manter conversões nos mappers MapStruct com `componentModel = "spring"`.
  Reutilizar os mappers existentes, sem regras de negócio ou consultas ao banco.
  Limitar referências aos pais e coleções no DTO para evitar recursão infinita
  e dependências circulares entre mappers.
- Não persistir automaticamente um grafo de filhos recebido no DTO quando o
  contrato gerencia esses filhos por endpoints próprios.

## Autenticação e propriedade

- Usar exclusivamente o pacote base `br.project.mywallet`. A segurança usa
  Spring Security com JWT Bearer; obter a identidade pelo contrato `CurrentUser`
  em `application/auth`, sem acoplar o domínio ao `SecurityContextHolder`.
- O login usa `username` exclusivo normalizado e senha. `name` é nome de
  exibição e pode se repetir; e-mail não autentica. Cadastrar contas pelo fluxo
  `UserUseCase.create(RegisterRequest)`, que aplica a política de senha e hash.
  Não criar contas sem username/hash nem copiar credenciais para `UserDTO`.
- Carteiras pertencem ao usuário autenticado. Nunca aceitar proprietário no
  DTO de criação/alteração. Ao criar carteira, resolver o usuário atual e
  atribuir o proprietário antes da validação do domínio.
- Consultar carteiras, meses e transações com o UUID do recurso e o UUID do
  proprietário na mesma consulta. Listagens também devem filtrar proprietário.
  Resolver pais com as queries já limitadas ao usuário atual, inclusive em
  mudanças de relacionamentos. Recurso alheio retorna 404; não usar consultas
  globais para validar acesso depois de carregar os dados.
- Novos endpoints de negócio exigem Bearer por padrão. Não adicionar `permitAll`
  para contornar testes. Os POSTs de autenticação usam cookie e proteção CSRF;
  manter seus contratos em `docs.md`, com CORS integrado ao Spring Security.
- Refresh tokens são opacos; persistir somente o hash. Preservar a rotação
  atômica, a expiração absoluta e a revogação confirmada da família em caso de
  reutilização, mesmo retornando 401. Não registrar senhas ou tokens nos logs.
- Testar isolamento com dois usuários, pais de outro proprietário, autenticação
  ausente, UUIDs e ausência de credenciais nas respostas. Testes com contexto
  completo usam chaves RSA temporárias geradas pelo suporte de testes; não
  versionar chaves nem desabilitar segurança para testar endpoints.

## Controllers e contrato HTTP

- Manter controllers enxutos: adaptar a entrada e delegar leituras à query e
  alterações ao use case. Não acessar repositórios nem implementar regras de
  negócio no controller.
- Preservar rotas e códigos existentes ao alterar endpoints. O padrão atual
  usa `/api/<resource>` e `/{uuid}` para identificar registros, GET para
  listar/buscar, POST para criar, PUT para
  atualizar e DELETE para excluir, retornando 200 nas operações com resposta
  e 204 na exclusão. Criar apenas as operações solicitadas.
- Reutilizar o tratamento centralizado em `GlobalExceptionHandler`, com
  `ProblemDetail`: recurso inexistente retorna 404 e entrada inválida retorna
  400. Adicionar exceções em `presentation/exception`; evitar capturas genéricas
  no controller que ocultem a causa ou convertam todo erro em 400.
- Ao mudar o contrato, documentar rotas, campos, enums e um exemplo de requisição
  em `docs.md`, seguindo o formato existente.

## Validar e entregar

Adicionar ou ajustar testes em `src/test/java/br/project/mywallet`, acompanhando os pacotes e usando
nomes `*Test.java` com métodos que expressem comportamento. Cobrir sucesso,
validação e recurso ausente quando aplicáveis; toda correção de bug deve incluir
regressão. Simular as fronteiras de persistência com Mockito. Para endpoints,
verificar contrato e erros HTTP; para grafos bidirecionais, verificar também a
serialização sem ciclos. Validar migrações e cascatas em PostgreSQL de testes
quando houver alterações nesses comportamentos.

Executar `mvn test` a partir do backend e `mvn clean package` quando a entrega
exigir validar o empacotamento. Testes PostgreSQL existentes dependem de
`MYWALLET_TEST_DATABASE_URL`, apontando para um banco exclusivo de testes; não
usar o banco da aplicação para essa validação. Informar testes ignorados e
impedimentos de execução, sem apresentá-los como validação concluída.

Ao finalizar, informar o comportamento entregue, as mudanças de contrato ou
esquema, as validações executadas e os agentes e skills que orientaram o trabalho.
