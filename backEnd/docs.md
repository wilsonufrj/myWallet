# MyWallet — API e autenticação

O backend usa Java 17, Spring Boot 3.4.1, Spring Security e PostgreSQL.
O pacote base é exclusivamente `br.project.mywallet`. Identificadores de código,
tabelas, contratos JSON e mensagens de erro usam inglês.

## Identificadores e propriedade

Toda entidade possui `id BIGSERIAL` interno e `uuid UUID NOT NULL UNIQUE` público.
O UUID é gerado na criação, ignorado quando enviado pelo cliente e preservado
nas atualizações. IDs numéricos não aparecem nos DTOs nem nas respostas aninhadas.
Os scripts SQL usam `DEFAULT gen_random_uuid()`.

Cada carteira pertence a um usuário por `wallet.user_id`. O proprietário é
obtido do JWT, nunca do corpo da requisição. Meses pertencem a uma carteira e
transações pertencem a um mês. Listagens, consultas, alterações, exclusões e
resolução de pais são limitadas ao proprietário autenticado. Dados de outro
usuário retornam 404, assim como UUIDs válidos inexistentes; UUID inválido retorna
400 depois de autenticado. Referências entre proprietários diferentes são
rejeitadas. Excluir carteira remove seus meses e transações; excluir mês remove
suas transações, sem remover usuários ou outras carteiras.

## Cadastro e login

`username` é o identificador exclusivo de login: 3 a 32 caracteres ASCII,
permitindo letras, números, ponto, hífen e sublinhado. Espaços externos são
removidos e o valor é convertido para minúsculas no cadastro e no login.
`name` é o nome de exibição e pode se repetir. O e-mail continua obrigatório,
normalizado e único, mas não é aceito como login.

A senha deve conter pelo menos 12 caracteres e no máximo 72 bytes UTF-8, sem
truncamento. Somente `password_hash` é persistido, usando BCrypt com custo 12 e
prefixo `{bcrypt}`. Senha, hash e refresh token não são retornados no JSON de
perfil. Atualizações internas de perfil preservam username e credenciais.
Não há endpoint público de listagem de usuários ou de alteração de credenciais.

| Método e rota | Entrada e resultado |
| --- | --- |
| `GET /api/auth/csrf` | Público; fornece cookie `XSRF-TOKEN` e JSON com `token` e `headerName` |
| `POST /api/auth/register` | Cadastro público; retorna perfil com UUID e status 201 |
| `POST /api/auth/login` | `username` e `password`; retorna access token e cookie de refresh, status 200 |
| `POST /api/auth/refresh` | Usa cookie de refresh; retorna novo access token e substitui o cookie, status 200 |
| `POST /api/auth/logout` | Revoga a família do cookie apresentado e remove o cookie, status 204 |
| `GET /api/auth/me` | Exige Bearer JWT; retorna apenas o próprio perfil |

Exemplo de cadastro, sem autenticação automática:

```json
{
  "username": "ana.ramos",
  "name": "Ana Ramos",
  "email": "ana@example.com",
  "password": "example-password-123",
  "birthDate": "1990-01-15"
}
```

`birthDate` é opcional e não pode estar no futuro. Login:

```json
{"username":"ana.ramos","password":"example-password-123"}
```

Resposta do login e da renovação:

```json
{"accessToken":"<JWT>","tokenType":"Bearer","expiresIn":900}
```

Credenciais incorretas retornam 401 com mensagem genérica. Username ou e-mail
já cadastrado retorna 409, inclusive em cadastros concorrentes. Entrada inválida
retorna 400. Erros da aplicação e de autenticação/CSRF usam `ProblemDetail`.
Respostas de autenticação possuem `Cache-Control: no-store`.

## Tokens, navegador e CSRF

O access token é um JWT RS256 com validade padrão de 15 minutos e tolerância de
relógio de 30 segundos. `sub` contém o UUID do usuário; o token também inclui
`iss`, `aud`, `iat`, `nbf`, `exp` e `jti`. São validados assinatura, algoritmo,
claims obrigatórias, emissor, audiência e datas. Envie-o somente no header
`Authorization: Bearer <JWT>` nas rotas protegidas.

O refresh token é opaco, gerado com 32 bytes aleatórios seguros e enviado apenas
no cookie `refreshToken`: HttpOnly, `SameSite=Lax`, caminho `/api/auth`, sem
`Domain` e com `Secure` em produção. Apenas SHA-256 do token é armazenado.
Cada login cria uma família independente, com prazo absoluto de sete dias.
Cada renovação consome o token anterior e mantém a expiração original.
Reutilização de token revogado invalida toda a família, inclusive tokens já
rotacionados. A rotação é serializada no PostgreSQL por bloqueio do usuário;
a revogação é confirmada mesmo quando a renovação retorna 401.

Logout revoga somente a família apresentada; outros dispositivos continuam
válidos. Sem cookie ou com cookie desconhecido, logout é idempotente. O JWT já
emitido continua válido até expirar: não há blacklist de access tokens.

Para um consumidor web:

1. Chamar `GET /api/auth/csrf` com credenciais/cookies habilitados.
2. Enviar o valor retornado em `X-XSRF-TOKEN`, junto com o cookie `XSRF-TOKEN`,
   em todos os POSTs de cadastro, login, refresh e logout. Sem CSRF válido,
   a resposta é 403. O cookie CSRF pode ser lido por JavaScript; o refresh não.
3. Guardar o access token em memória e usá-lo nas chamadas da API financeira e
   de `/api/auth/me`.
4. Renovar com `POST /api/auth/refresh`, usando cookies e CSRF, sem enviar um
   Bearer expirado. Serializar tentativas de renovação no cliente: duas chamadas
   com o mesmo refresh são tratadas como reutilização e invalidam a família.
5. No logout, descartar o access token localmente e chamar a rota de logout.

A API não usa sessão HTTP, formulário de login ou HTTP Basic. As rotas
financeiras, autenticadas exclusivamente por Bearer, dispensam CSRF. Cookies
não autenticam essas rotas. CORS permite somente origens configuradas,
credenciais e os headers `Authorization`, `Content-Type` e `X-XSRF-TOKEN`.
O preflight é liberado para origens permitidas.

A configuração `SameSite=Lax` pressupõe frontend e API no mesmo site em
produção. O desenvolvimento em `localhost` com portas diferentes é suportado.
O React existente ainda precisa ser adaptado ao contrato atual; esta entrega
altera somente o backend.

## API financeira

As bases `/api/wallet`, `/api/month` e `/api/transaction` exigem autenticação:

| Método | Operação |
| --- | --- |
| `POST` | Criar, resposta 200 |
| `GET` | Listar somente registros próprios, resposta 200 |
| `GET /{uuid}` | Consultar registro próprio, resposta 200 |
| `PUT /{uuid}` | Atualizar registro próprio, resposta 200 |
| `DELETE /{uuid}` | Excluir registro próprio, resposta 204 |

Carteiras são criadas com `{"name":"Personal"}` e recebem o mês atual.
Para criar um mês: `name`, `year` e `wallet: {"uuid":"<wallet-uuid>"}`.
Para criar ou atualizar uma transação:

```json
{
  "date": "2026-12-03",
  "description": "Grocery store",
  "amount": 120.0,
  "installments": 1,
  "income": false,
  "bank": "NUBANK",
  "paymentMethod": "PIX",
  "status": "UNPAID",
  "responsiblePerson": "Wilson",
  "month": {"uuid":"7f906b98-1461-4c65-8f18-6335f8146b82"},
  "transactionType": "DEBIT"
}
```

Enums são strings: bancos `ITAU`, `PICPAY`, `NUBANK`; formas de pagamento
`CASH`, `CARD`, `PIX`; status `PAID`, `UNPAID`; tipos `DEBIT`, `CREDIT`,
`INVESTMENT`. `income` é obrigatório, inclusive quando `false`. Coleções filhas
são gerenciadas pelos endpoints dos respectivos filhos. Referências aos pais
são limitadas nos mappers para evitar recursão na serialização.

## Configuração de chaves e execução

As configurações comuns ficam em `src/main/resources/application.yaml`.
Os arquivos `application-dev.yaml` e `application-prod.yaml` sobrescrevem
somente os valores específicos de cada ambiente. Sem um perfil explícito,
o padrão é `dev`; para produção, definir `SPRING_PROFILES_ACTIVE=prod`.

Em desenvolvimento, a conexão padrão é
`jdbc:postgresql://localhost:5432/mywallet`, com usuário `postgres`.
Definir `SPRING_DATASOURCE_PASSWORD` antes de iniciar a aplicação; a senha
não fica nos arquivos de configuração. Em produção, definir também
`SPRING_DATASOURCE_URL` e `SPRING_DATASOURCE_USERNAME`. Essas variáveis
também permitem sobrescrever a conexão em desenvolvimento.

Os dois perfis herdam os padrões de porta (`8082`), JPA e Flyway do arquivo
comum. As variáveis `SERVER_PORT`, `SPRING_JPA_HIBERNATE_DDL_AUTO`,
`SPRING_JPA_SHOW_SQL`, `SPRING_JPA_PROPERTIES_HIBERNATE_FORMAT_SQL`,
`SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT`, `SPRING_FLYWAY_LOCATIONS` e
`SPRING_FLYWAY_ENABLED` permitem sobrescrever esses valores quando necessário.

No perfil `dev`, deixar `JWT_PRIVATE_KEY_LOCATION` e `JWT_PUBLIC_KEY_LOCATION`
vazias gera um par RSA de 2048 bits em memória, sem arquivos ou diretórios.
O par muda a cada reinício, invalidando os access tokens anteriores; faça login
novamente ou renove o token. Se uma localização for configurada, ambas são exigidas
e o par informado é validado normalmente.

Em produção, a aplicação exige um par RSA persistente de pelo menos 2048 bits. As chaves não
são geradas automaticamente em produção; arquivos ausentes, inválidos, fracos
ou incompatíveis impedem a inicialização. Gerar fora do repositório:

```bash
wallet_keys_dir="$HOME/.config/mywallet/keys"
install -d -m 700 "$wallet_keys_dir"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$wallet_keys_dir/private.pem"
chmod 600 "$wallet_keys_dir/private.pem"
openssl pkey -in "$wallet_keys_dir/private.pem" -pubout -out "$wallet_keys_dir/public.pem"
export JWT_PRIVATE_KEY_LOCATION="file:$wallet_keys_dir/private.pem"
export JWT_PUBLIC_KEY_LOCATION="file:$wallet_keys_dir/public.pem"
mvn spring-boot:run
```

Usar as mesmas chaves nas instâncias da API e preservá-las entre reinícios.
Esta versão não oferece rotação gradual de chaves: substituir o par invalida
JWTs assinados pelo par anterior.

| Variável | Padrão |
| --- | --- |
| `JWT_PRIVATE_KEY_LOCATION` | Opcional em dev; obrigatória em produção; PEM PKCS#8 |
| `JWT_PUBLIC_KEY_LOCATION` | Opcional em dev; obrigatória em produção; PEM X.509 |
| `JWT_ISSUER` | `mywallet` |
| `JWT_AUDIENCE` | `mywallet-api` |
| `JWT_ACCESS_TTL` | `15m` |
| `JWT_REFRESH_TTL` | `7d` |
| `AUTH_ALLOWED_ORIGINS` | `http://localhost:3000`, lista separada por vírgulas |
| `AUTH_SECURE_COOKIES` | `false` em dev; produção força `true` |

## Migrações e arquitetura

Como o banco da aplicação ainda não foi inicializado, os scripts iniciais foram
reorganizados e não representam upgrade de um banco já migrado:

```text
V1__create_users.sql
V2__create_wallet.sql
V3__create_month.sql
V4__create_transaction.sql
V5__create_refresh_tokens.sql
insert/V6__insert_admin_example_wallet.sql
```

Na inicialização, o Flyway procura scripts recursivamente em `db/migration`,
incluindo a pasta `insert`. A migração V6 cria a conta de demonstração com
username `admin`, senha `admin` e e-mail `admin@example.com`, além da carteira
`Example wallet`, com o mês atual e os dois anteriores. Cada mês recebe quatro
transações: salário, compras, internet e investimento (12 no total).
A senha é persistida somente como hash BCrypt de custo 12 com prefixo `{bcrypt}`.
Esta carga de demonstração é a exceção à senha mínima de 12 caracteres do cadastro;
a validação do endpoint de cadastro continua igual. A conta usa as permissões
de usuário existentes: o nome `admin` não adiciona privilégios administrativos.

A carga é executada uma única vez pelo Flyway, sem duplicar dados ou redefinir
senha nos reinícios. Se `admin` já existir, suas credenciais e perfil são
preservados e a carteira de exemplo é vinculada a ele. A V6 é aplicada em todos
os perfis que incluam `classpath:db/migration` nas localizações do Flyway.

Chaves estrangeiras continuam numéricas;
os índices incluem proprietário da carteira, hash e família dos refresh tokens.
As tabelas são `users`, `wallet`, `month`, `transaction` e `refresh_tokens`.

Consultas e casos de uso ficam em `application/<domain>/query` e `usecase`;
regras e entidades ficam em `domain`; persistência, mappers e implementações de
segurança ficam em `infrastructure`; controllers e exceções ficam em
`presentation`. A aplicação acessa identidade, autenticação, hash e emissão de
tokens por interfaces em `application/auth`, sem Spring Security no domínio.

## Validação e limites

`mvn test` executa os testes unitários; os testes PostgreSQL são habilitados por:

```bash
MYWALLET_TEST_DATABASE_URL=jdbc:postgresql://localhost:55439/postgres mvn clean package
```

Usar banco exclusivo de testes. Usuário opcional:
`MYWALLET_TEST_DATABASE_USER` (padrão `postgres`); senha opcional:
`MYWALLET_TEST_DATABASE_PASSWORD` (padrão vazio). As chaves RSA de teste são
criadas temporariamente fora do repositório. Sem a URL, os testes PostgreSQL
são ignorados.

A suíte cobre cadastro e duplicidade concorrente, login por username, senhas,
JWTs válidos e inválidos, chaves inválidas, cookies, CSRF, CORS, rotação e replay
de refresh, logout por dispositivo, expiração, propriedade dos dados,
relacionamentos, UUIDs e exclusões em cascata.

Recuperação de senha, verificação de e-mail, alteração de username, login social,
administração, compartilhamento de carteiras e mudanças no React ficam fora
desta etapa.

Orientações utilizadas: `.ia/agents/novas-features.md`, skill
`.ia/skills/criar-entidades-controllers/SKILL.md` e `skill-creator` para atualizar
as orientações.
