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
obtido do JWT, nunca do corpo da requisição. Anos pertencem a uma carteira,
meses pertencem a um ano dessa carteira e transações pertencem a um mês. Listagens, consultas, alterações, exclusões e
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

Carteiras são criadas com `{"name":"Personal"}` e recebem dois anos completos:
o ano da criação e o seguinte, conforme o calendário `America/Sao_Paulo`.
Uma carteira criada em dezembro de 2026 recebe 2026 e 2027, cada um com janeiro
a dezembro (24 meses). A coleção `years` contém os anos com UUID, número do ano
e seus meses em ordem de calendário. A coleção `months` continua disponível
para os consumidores existentes; sua ordem não identifica o mês atual.
Cada mês inclui `walletYearUuid` somente para leitura, além de `year` e `wallet`.
Coleções de anos e meses enviadas na criação da carteira são ignoradas.

### Anos da carteira

| Método e rota | Entrada e resultado |
| --- | --- |
| `POST /api/wallet-year` | Cria um ano e seus 12 meses, com recorrências elegíveis; 200 |
| `GET /api/wallet-year?walletUuid=<uuid>` | Lista os anos da carteira, em ordem crescente; 200 |
| `GET /api/wallet-year/{uuid}` | Consulta um ano com seus meses; 200 |

Todas as rotas exigem Bearer JWT e resolvem carteira e ano pelo proprietário.
Criar outro ano usa, por exemplo:

```json
{"year":2028,"wallet":{"uuid":"7f906b98-1461-4c65-8f18-6335f8146b82"}}
```

`year` deve estar entre 1 e 9999. Ano duplicado na mesma carteira retorna 409;
entrada inválida retorna 400; carteira ou ano inexistente ou alheio retorna 404.
UUID enviado pelo cliente é ignorado e `months` é somente leitura. Os meses
recebem os lançamentos das recorrências ativas da carteira a partir do mês
atual, incluindo anos futuros; meses anteriores permanecem históricos.
A criação inteira é transacional e as escritas são serializadas por carteira.

O contrato existente de mês continua aceitando `name`, `year` e
`wallet: {"uuid":"<wallet-uuid>"}`. Quando necessário, cria o ano e completa os
outros meses. Um período já existente retorna 409, inclusive os meses criados
pela projeção. Os fluxos de parcelamento e de fatura também vinculam os meses
a um ano. Registrar uma fatura mantém a regra existente de não gerar novas
dívidas recorrentes durante esse processamento.

A migração `V16__create_wallet_years.sql` agrupa os meses existentes por carteira
e ano, completa os meses ausentes e preserva UUIDs e referências das transações.
Não recria lançamentos históricos nem inventa valores recorrentes na migração.
A chave estrangeira garante que o mês e seu ano pertencem à mesma carteira e
ao mesmo período. Excluir a carteira remove também seus anos e meses.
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

### Clonar transações para outra carteira

`POST /api/transaction/clone` exige Bearer JWT e copia as transações selecionadas
para um mês **existente em outra carteira** do usuário autenticado:

```json
{
  "transactionUuids": ["6081b6c4-939d-445d-b5c1-fd35669584f3"],
  "targetMonthUuid": "7f906b98-1461-4c65-8f18-6335f8146b82"
}
```

Retorna 200 com uma lista de `TransactionDTO`, na ordem solicitada, com novos
UUIDs e referência ao mês de destino. Preserva data original (sem ajustá-la ao
mês de destino), descrição, valor, quantidade e número da parcela, receita ou
despesa, banco, forma de pagamento, status, responsável e tipo. As cópias são
lançamentos avulsos: não herdam cartão, categoria ou vínculo de recorrência,
nem grupo de parcelamento. Para despesas de crédito, enviar também
`targetCreditCardUuid`, obrigatório, de um cartão da carteira de destino; o
banco passa a ser o desse cartão e a cópia fica paga com crédito. A data deve
pertencer ao mês escolhido. Cobranças de fatura não podem ser clonadas.
Nenhum lançamento de origem é alterado.

A lista deve ser não vazia, sem UUIDs nulos ou repetidos. Entrada inválida ou
qualquer origem na mesma carteira do destino retorna 400. Mês ou transação
inexistente ou de outro proprietário retorna 404. Todo o lote é atômico: uma
falha desfaz todas as cópias. Repetir uma requisição válida cria novas cópias.
Não cria carteiras, meses, cartões ou regras de recorrência.

## Transações recorrentes por carteira

Cada carteira pode cadastrar custos fixos (`FIXED_EXPENSE`), luxos inegociáveis
(`NON_NEGOTIABLE_LUXURY`) e ganhos recorrentes (`RECURRING_INCOME`). O cadastro
é independente dos lançamentos de cada mês. As rotas exigem JWT Bearer e
resolvem a carteira e seus filhos exclusivamente pelo proprietário autenticado.

| Método e rota | Resultado |
| --- | --- |
| `POST /api/recurring-transaction` | Cadastra e gera os lançamentos elegíveis; 200 |
| `POST /api/recurring-transaction/clone` | Clona recorrências selecionadas para outra carteira; 200 |
| `GET /api/recurring-transaction?walletUuid=<uuid>` | Lista as recorrências ativas da carteira; 200 |
| `GET /api/recurring-transaction/{uuid}` | Consulta recorrência ativa; 200 |
| `PUT /api/recurring-transaction/{uuid}` | Atualiza e sincroniza lançamentos elegíveis; 200 |
| `DELETE /api/recurring-transaction/{uuid}` | Exclui logicamente a recorrência; 204 |

Exemplo de cadastro ou atualização:

```json
{
  "wallet": {"uuid": "7f906b98-1461-4c65-8f18-6335f8146b82"},
  "description": "Streaming",
  "amount": 40.90,
  "category": "NON_NEGOTIABLE_LUXURY",
  "dayOfMonth": 20,
  "bank": "NUBANK",
  "paymentMethod": "CARD",
  "transactionType": "CREDIT",
  "responsiblePerson": "Wilson"
}
```

Todos esses campos são obrigatórios. A resposta acrescenta `uuid` e `income`,
este derivado da categoria e somente para leitura. UUID enviado na criação
é ignorado; na edição, a identidade persistida é preservada. A carteira do
cadastro não pode ser alterada. Não são aceitos proprietários ou cadastros
implícitos de carteiras e outros filhos.

| Categoria | Regras |
| --- | --- |
| `FIXED_EXPENSE` | `income=false`, `transactionType=DEBIT`, pagamento `CASH`, `CARD` ou `PIX` |
| `NON_NEGOTIABLE_LUXURY` | `income=false`, `DEBIT` ou `CREDIT`; crédito exige `CARD` |
| `RECURRING_INCOME` | `income=true`, `transactionType=DEBIT`, recebimento `CASH` ou `PIX` |

O tipo `CREDIT` para ganhos segue a convenção existente de entrada na conta;
o campo `income` distingue o recebimento de uma despesa no crédito.
Descrição e responsável não podem estar em branco e têm até 255 caracteres.
O valor deve ser positivo, caber em `NUMERIC(15,2)` e ter no máximo duas casas
decimais significativas. Valores de transações, inclusive manuais, passam a
usar `BigDecimal` e centavos no banco, mantendo números no contrato JSON.

`dayOfMonth` aceita 1 a 31; nos meses mais curtos, o lançamento usa o último
dia disponível. Cada lançamento nasce com `installments=1` e `status=UNPAID`.
Confirmar um pagamento ou recebimento usa o `PUT /api/transaction/{uuid}`
existente, com `status=PAID` e os demais campos da transação.

### Clonar recorrências para outra carteira

`POST /api/recurring-transaction/clone` copia os cadastros de recorrência
selecionados para uma carteira existente do usuário autenticado:

```json
{
  "recurringTransactionUuids": ["6081b6c4-939d-445d-b5c1-fd35669584f3"],
  "targetWalletUuid": "7f906b98-1461-4c65-8f18-6335f8146b82"
}
```

Exige Bearer JWT e retorna 200 com uma lista de `RecurringTransactionDTO` na
ordem solicitada. Cada cópia possui novo UUID, mantém descrição, valor,
categoria, dia do mês, banco, forma de pagamento, tipo e responsável, e nasce
ativa, sem vínculo com o cartão de origem. Para crédito, enviar
`targetCreditCardUuid`, obrigatório, de um cartão da carteira de destino; as
ocorrências geradas ficam pagas com crédito, com faturas pendentes. As regras originais permanecem
inalteradas. Não copia pagamentos, exceções ou ocorrências da origem.

As novas recorrências geram seus próprios lançamentos pendentes no mês atual
e nos futuros **já existentes** no destino, seguindo as regras normais de
sincronização, inclusive o ajuste do dia em meses curtos. Meses futuros criados
depois também recebem essas recorrências. Não cria meses nem altera lançamentos
anteriores ou recorrências existentes no destino.

A lista deve ser não vazia, sem UUIDs nulos ou repetidos; qualquer origem na
mesma carteira do destino retorna 400. Carteira ou recorrência inexistente,
excluída logicamente ou de outro proprietário retorna 404. O lote inteiro,
incluindo regras e lançamentos gerados, é atômico. Repetir uma requisição válida
cria novas cópias. Para copiar somente um lançamento mensal avulso, utilizar
`POST /api/transaction/clone` com seu UUID de transação.

### Geração e exceções mensais

- Criar um mês gera suas recorrências ativas. Cadastrar uma recorrência também
  preenche o mês atual e os futuros já cadastrados na carteira.
- Editar a recorrência atualiza apenas transações pendentes gerenciadas no mês
  atual e nos futuros. Excluir a recorrência remove somente esses lançamentos
  e impede novas gerações. Meses anteriores e transações manuais permanecem.
- Pagamentos/recebimentos confirmados e alterações manuais são preservados.
  Uma edição efetiva de transação gera uma exceção para aquele mês, inclusive
  a confirmação de pagamento. Reenviar os mesmos valores não gera exceção.
- Excluir uma transação recorrente cancela somente sua ocorrência mensal.
  Sincronizações não a recriam; a recorrência continua nos próximos meses.
- Exceções mantêm as regras da categoria histórica, uma parcela e a data dentro
  do mês de origem. Uma transação recorrente não pode mudar de mês.
- Cada transação guarda sua própria cópia dos dados e da categoria. A resposta
  inclui `recurringTransactionUuid` e `recurringCategory`, somente para leitura;
  ambos são nulos em lançamentos manuais. A origem permanece identificável
  mesmo após excluir o cadastro da recorrência.

As ocorrências internas têm estados `MANAGED`, `OVERRIDDEN` e `SKIPPED`, e
unicidade por recorrência/mês. Não há endpoint para manipulá-las diretamente.
Operações financeiras de escrita são serializadas por carteira; a geração e
suas alterações são atômicas, com rollback integral em caso de erro.

O calendário financeiro usa `America/Sao_Paulo`. Não há preenchimento de meses
anteriores ao mês atual, agendador para criar meses, data final ou parcelamento
entre meses nesta versão. Uma carteira nova continua criando o mês atual; como
seu cadastro de recorrências começa vazio, adicionar recorrências preenche esse
mês em seguida.

### Calendário, migração e erros

`Month.name` aceita nomes completos em português ou inglês, sem distinguir
maiúsculas/minúsculas, e retorna o nome inglês padronizado (`JANUARY` a
`DECEMBER`). `Março` e `Marco` são aceitos. `year` aceita 1 a 9999. Nomes
personalizados passam a retornar 400. Um mesmo período só pode existir uma vez
por carteira; duplicidade retorna 409. Mês com transações ou ocorrências não
pode mudar de período ou carteira (409). Meses vazios ainda podem ser alterados.

As migrações **V8** e **V9** normalizam meses, convertem os valores existentes
para `NUMERIC(15,2)` com arredondamento `HALF_UP`, adicionam categorias históricas
e criam `recurring_transaction` e `recurring_occurrence`. A V8 interrompe com
diagnóstico caso encontre nomes desconhecidos, anos inválidos, períodos
duplicados ou valores monetários não finitos/fora do limite. Corrigir esses
dados antes de reaplicar a migração; nenhum registro é mesclado ou excluído
para resolver conflitos automaticamente. Transações existentes continuam manuais.

Excluir um mês remove suas transações e ocorrências, preservando os cadastros
de recorrência. Recriar o mês atual/futuro gera novas ocorrências. Excluir uma
carteira remove também todos os seus cadastros e ocorrências, inclusive os
excluídos logicamente.

Entradas inválidas retornam 400; recursos inexistentes, excluídos logicamente ou
de outro proprietário retornam 404. Sem Bearer, a resposta é 401. Conflitos de
período ou mudança concorrente de carteira retornam 409; neste último caso,
o cliente pode recarregar os dados e repetir a operação. Erros usam `ProblemDetail`.

## Cartões de crédito e faturas

Cada `CreditCard` pertence a uma carteira e possui `name`, `bank`, `paymentDay`
(dia mensal de vencimento, de 1 a 31), `creditLimit` (limite total),
`closingDaysBeforePayment` (fechamento sete dias antes do vencimento,
calculado automaticamente) e uma lista de
`transactions`. As rotas exigem Bearer JWT e limitam o acesso ao proprietário
da carteira. `closingDaysBeforePayment` é somente leitura, sempre 7; não é
necessário enviá-lo no cadastro. O fechamento exato de cada ciclo aparece
como `closingDate` na fatura.

O relacionamento é bidirecional: `CreditCard.wallet` é o lado `ManyToOne`
e `Wallet.creditCards` é o lado `OneToMany`. Uma carteira pode ter vários
cartões, e cada cartão pertence a uma única carteira. As respostas de carteira
incluem `creditCards`, somente para leitura; os cartões continuam sendo
cadastrados por `/api/credit-card`. Referências aninhadas à carteira omitem
suas coleções para evitar ciclos. A chave estrangeira `credit_card.wallet_id`
e a exclusão em cascata já estão na V11; esta associação inversa não exige
outra migração.

| Método e rota | Resultado |
| --- | --- |
| `POST /api/credit-card` | Cadastra cartão; 200 |
| `GET /api/credit-card?walletUuid=<uuid>` | Lista cartões da carteira; 200 |
| `GET /api/credit-card/{uuid}` | Consulta cartão e suas transações; 200 |
| `PUT /api/credit-card/{uuid}` | Altera o cartão; 200 |
| `DELETE /api/credit-card/{uuid}` | Exclui cartão sem vínculos; 204 |
| `POST /api/credit-card/{uuid}/expenses` | Cria compra e distribui parcelas; 200 |
| `POST /api/credit-card/{uuid}/assign-expenses` | Associa compras e recorrências existentes; 200 |
| `DELETE /api/credit-card/{uuid}/installment-group/{groupUuid}` | Exclui parcelas de um grupo ainda não quitado; 204 |
| `PUT /api/credit-card/{uuid}/limit` | Configura ou altera o limite do cartão; 200 |
| `GET /api/credit-card/{uuid}/invoice?year=2027&month=1` | Fatura a vencer em janeiro de 2027; 200 |
| `GET /api/month/{uuid}/credit-card-invoices` | Faturas com compras, agrupadas por cartão, devidas nesse mês; 200 |

Cadastro:

```json
{
  "name": "Personal card",
  "bank": "NUBANK",
  "paymentDay": 10,
  "creditLimit": 3000.00,
  "wallet": {"uuid": "7f906b98-1461-4c65-8f18-6335f8146b82"}
}
```

A resposta acrescenta `uuid`, `usedLimit`, `availableLimit` e `transactions`.
UUID enviado na criação é ignorado; a lista de transações é somente leitura.
As compras são cadastradas
e alteradas em `/api/transaction`, incluindo `creditCardUuid` no contrato
existente. O cartão deve pertencer à mesma carteira do mês da transação,
com `income=false`, `paymentMethod=CARD`, `transactionType=CREDIT` e o mesmo
`bank` do cartão. A data da compra deve pertencer ao mês informado.

`POST /api/credit-card/{uuid}/expenses` recebe `date`, `description`, `amount`
(valor total), `installments` (1 a 120) e `responsiblePerson`. Distribui o valor
em parcelas com centavos exatos, uma por ciclo consecutivo, e retorna as
transações criadas. `status` recebido não altera a regra de compra paga com crédito.
`POST /api/credit-card/{uuid}/assign-expenses` recebe listas
`transactionUuids` e `recurringTransactionUuids`, com pelo menos uma seleção.

### Compra paga com crédito e quitação da fatura

Novas despesas e recorrências de crédito exigem `creditCardUuid`. A compra ou
parcela vinculada fica automaticamente `PAID` no mês de origem: esse status
representa o pagamento ao estabelecimento com crédito. O cartão continua com o
limite comprometido até a **quitação da fatura**, independentemente do status
recebido na compra. Registros antigos sem cartão continuam disponíveis para
associação e mantêm o comportamento anterior até serem associados.

O limite utilizado soma todas as compras cujas faturas ainda não foram
quitadas, inclusive parcelas futuras. O fechamento não libera limite. O
pagamento integral de uma fatura libera somente o valor das suas compras.
Compras novas, inclusive enviadas com `status=PAID`, não podem ultrapassar o
limite disponível. Cartões antigos sem limite configurado bloqueiam novas
compras, mas permitem reconciliar e quitar faturas existentes.

`PUT /api/credit-card/{uuid}/limit` recebe `{"creditLimit":3000.00}`. O valor
usa `NUMERIC(15,2)`, deve ser positivo, ter no máximo duas casas decimais e não
pode ficar abaixo do limite utilizado. UUID inexistente ou alheio retorna 404.
Alterações no dia de vencimento são bloqueadas enquanto o cartão possuir
compras ou recorrências vinculadas, preservando os ciclos registrados.

### Ciclo e fechamento automático

O fechamento continua sete dias corridos antes do vencimento. Compras no dia
do fechamento entram na fatura que está terminando; depois dele, entram no
ciclo seguinte. Com vencimento dia 10, uma compra em `2026-12-04` pertence à
fatura de `2027-01-10`, que fecha em `2027-01-03`. Uma compra anterior ao
fechamento pode vencer no mesmo mês. Vencimentos 29, 30 e 31 usam o último dia
do mês quando necessário, inclusive em anos bissextos.

As faturas são persistidas com UUID público, cartão, período, datas e estado:
`OPEN` (aberta), `CLOSED` (fechada e pendente) ou `PAID` (quitada). As datas de
um ciclo registrado são preservadas. A consulta individual sem compras pode
retornar uma prévia vazia com `uuid=null` e sem transação de pagamento.

O processamento ocorre na inicialização e a cada minuto, recuperando ciclos
vencidos durante indisponibilidade. O dia de fechamento é inclusivo: a fatura
só fecha quando a data atual em `America/Sao_Paulo` for posterior a ele.
`mywallet.invoices.interval-ms` configura o intervalo, por padrão `60000`.
Consultas GET não alteram dados.

Após fechar uma fatura com compras, gerar exatamente uma transação `UNPAID`,
com data de vencimento, descrição `Invoice payment - <card name>`, tipo `DEBIT`
e forma `PIX`, no mês de vencimento da mesma carteira. O mês é criado quando
necessário, sem antecipar novas recorrências. Essa cobrança não é uma compra
do cartão e não entra novamente no limite ou na composição da fatura.

### Contrato de consulta e pagamento

`GET /api/credit-card/{uuid}/invoice?year=2027&month=1` retorna:

```json
{
  "uuid": "be5dfc68-695a-4c4e-9071-d98b4235f260",
  "status": "CLOSED",
  "paymentTransactionUuid": "21ef108e-7885-4c03-8b80-98b3505ee678",
  "creditCardUuid": "d9e7591a-e901-4e87-ae25-3247db1a5771",
  "cardName": "Personal card",
  "bank": "NUBANK",
  "periodStart": "2026-12-04",
  "closingDate": "2027-01-03",
  "paymentDate": "2027-01-10",
  "total": 120.00,
  "paidTotal": 0.00,
  "unpaidTotal": 120.00,
  "transactions": []
}
```

A lista `transactions`, abreviada acima, contém as compras e parcelas, nunca
a cobrança da própria fatura. A consulta por
`GET /api/month/{uuid}/credit-card-invoices` lista somente faturas com compras
para vencimento naquele mês. `paidTotal` e `unpaidTotal` representam a quitação
da **fatura**, sem somar os status das compras.

Pagar ou desfazer o pagamento integral:

```http
PUT /api/credit-card/{uuid}/invoice/payment?year=2027&month=1
Authorization: Bearer <access token>
Content-Type: application/json

{"status":"PAID"}
```

Também é possível usar `PUT /api/credit-card/invoice/{invoiceUuid}/payment`
com o mesmo corpo. Ambas retornam 200 com a fatura atualizada. Enviar `UNPAID`
desfaz a quitação, reabre a fatura como `CLOSED` e recompõe o limite utilizado.
Repetir o mesmo estado é idempotente. Caso a reversão deixe o limite disponível
negativo, novas compras ficam bloqueadas. Não há pagamento parcial, juros ou
multas nesta etapa. Fatura aberta ou vazia não pode ser quitada (409).

Transações expõem os campos somente leitura `creditCardInvoiceUuid`,
`creditCardInvoiceStatus` e `invoicePayment`. Compras apontam para sua fatura;
a cobrança gerada tem `invoicePayment=true` e `creditCardUuid=null`.

### Correções, relatórios e histórico

Enquanto a fatura estiver pendente, alterações, exclusões e transferências de
compras recalculam suas cobranças na mesma transação. Excluir a última compra
remove a cobrança pendente. Após a quitação, compras e cobranças ficam
protegidas contra alterações, inclusive pela exclusão do mês ou do grupo de
parcelas e pela sincronização de recorrências. Desfazer a quitação permite
corrigir novamente as compras. A exclusão da carteira continua removendo seus
registros financeiros.

Cobranças geradas não podem ser criadas, editadas, excluídas ou clonadas pelas
operações genéricas de transações; usar as rotas de pagamento para quitá-las.
O frontend mantém as compras no mês de origem e mostra a cobrança no mês do
vencimento. Compras vinculadas não reduzem o saldo de caixa. A cobrança reduz
o saldo somente quando paga; o balanço não soma compra e fatura como duas
saídas. Relatórios de consumo e rateio excluem as cobranças das faturas.

A migração **V15** cria `credit_card_invoice` e adiciona o vínculo das compras.
Compras antigas vinculadas passam a `PAID`, sem presumir quitação das faturas.
A reconciliação de inicialização cria as faturas históricas pendentes e suas
cobranças quando já fechadas. Conferir e quitar manualmente as faturas antigas
já pagas. UUIDs, valores e vínculos existentes são preservados; não se infere
cartão para transações antigas sem vínculo.

Todas as operações exigem JWT Bearer e acesso limitado ao proprietário.
Recursos inexistentes ou de outro proprietário retornam 404; entradas inválidas
retornam 400 e ausência de Bearer retorna 401. Regras que impedem alterar uma
fatura quitada ou uma cobrança gerada retornam 409 com `ProblemDetail`.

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
V7__create_goal.sql
V8__standardize_months_and_amounts.sql
V9__create_recurring_transactions.sql
V10__recurring_income_debit.sql
V11__create_credit_cards.sql
V12__credit_card_closing.sql
V13__credit_card_limit.sql
V14__credit_card_installments_and_recurring.sql
V15__persist_credit_card_invoices.sql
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
As tabelas são `users`, `wallet`, `month`, `transaction`, `refresh_tokens`,
`goal`, `recurring_transaction`, `recurring_occurrence`, `credit_card` e `credit_card_invoice`.

Consultas e casos de uso ficam em `application/<domain>/query` e `usecase`;
regras e entidades ficam em `domain`; persistência, mappers e implementações de
segurança ficam em `infrastructure`; controllers e exceções ficam em
`presentation`. A aplicação acessa identidade, autenticação, hash e emissão de
tokens por interfaces em `application/auth`, sem Spring Security no domínio.

## Balanço mensal

`GET /api/month/{uuid}/balance` exige JWT Bearer e consulta somente dados do
proprietário autenticado. UUID inválido retorna 400; mês inexistente ou de outro
usuário retorna 404. A consulta não cria meses, lançamentos ou faturas.

Exemplo de resposta:

```json
{
  "monthUuid": "664acaf7-e17d-4f9c-bef4-25abe03aa559",
  "year": 2026,
  "month": 12,
  "incomeTotal": 6000.00,
  "receivedIncomeTotal": 5000.00,
  "debitExpenseTotal": 350.00,
  "creditExpenseTotal": 700.00,
  "expenseTotal": 1050.00,
  "investmentTotal": 600.00,
  "availableBalance": 4650.00,
  "nextMonth": { "year": 2027, "month": 1, "projectedBalance": 3300.00 }
}
```

`incomeTotal` soma ganhos cadastrados; `receivedIncomeTotal` soma apenas os
recebidos (`PAID`). `availableBalance` corresponde aos ganhos recebidos menos
saídas pagas, incluindo investimentos e faturas quitadas. Pendências não
reduzem esse saldo. Desfazer um pagamento reverte seu efeito.

`debitExpenseTotal` e `creditExpenseTotal` incluem gastos pagos e pendentes;
`expenseTotal` é a soma dos dois. `investmentTotal` inclui investimentos pagos
e pendentes, apresentados separadamente dos gastos.

Compras vinculadas a cartões entram pelo total da fatura no mês de seu
`paymentDate`. O status `PAID` da compra não representa quitação da fatura.
Somente faturas `PAID` reduzem o saldo disponível. A compra e o débito gerado
para pagamento da fatura são excluídos das somas diretas, evitando duplicidade.
Créditos legados sem cartão pertencem ao mês cadastrado na transação.

`nextMonth.projectedBalance` soma todos os ganhos cadastrados no mês seguinte
e desconta todos os compromissos daquele mês, incluindo investimentos e
faturas abertas, fechadas ou pagas. A previsão não transfere sobras do mês
atual nem replica receitas. Se o próximo mês ainda não existir, seus
lançamentos são considerados vazios, mas faturas existentes continuam sendo
contabilizadas. Saldos negativos são preservados. Não há alteração de esquema.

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
