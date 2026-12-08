# CR-031 Correção dos gastos e do balanço mensal

A causa do cálculo incorreto está no backend, em `GET /api/month/{uuid}/balance`. A consulta é refeita pelo frontend após a alteração do status, mas a API soma despesas pagas e pendentes igualmente. A correção financeira permanece pendente no backend, conforme a restrição da CR de não implementar um cálculo paliativo no frontend.

Esta entrega amplia a cobertura de regressão da sincronização e documenta a mudança necessária na API. Não altera componentes de produção, layout, dependências ou regras de fatura.

## Arquitetura e contratos

| Responsabilidade | Implementação |
| --- | --- |
| HTTP e erros | `src/services/api.ts`, cliente Axios autenticado e `apiErrorMessage` |
| DTO da transação | `src/domain/Transacao.ts` |
| DTO do balanço | `src/domain/MonthBalance.ts`, equivalente ao `MonthBalanceDTO` do backend |
| Conversão de status e dados para a interface | `transactionToView` em `src/pages/Home/homeSlice.ts` |
| Payload de edição | `transactionPayload` em `src/services/transactions.ts` |
| Estado compartilhado | Redux Toolkit em `src/redux/store.ts` e `src/pages/Home/homeSlice.ts` |
| Carregamento e atualização do mês e balanço | `src/pages/Mes/Resumo.tsx` |
| Indicadores e gráficos | `src/pages/Mes/Balanco.tsx`, `src/components/BarChart.tsx` e `src/components/PieChart.tsx` |
| Edição de status | `src/pages/Mes/Rateio.tsx` e `src/components/TransacaoGastosDialog.tsx` |
| Tabelas | `src/pages/Mes/Planilhas.tsx` e `src/components/DataTableGastos.tsx` |
| Cartões e faturas | `src/components/CartoesCreditoTab.tsx`, `src/components/InvoicePaymentButton.tsx` e `src/pages/Cartoes/cartoesSlice.ts` |

O projeto usa `useAppDispatch` e `useAppSelector` para compartilhar o estado. Não usa TanStack Query nem possui query keys para invalidar. `home.balanco` recebe o DTO completo do servidor; as ações de alteração das listas não recalculam indicadores financeiros.

O enum do backend `domain/enums/Status.java` contém somente `PAID` e `UNPAID`. O frontend possui a mesma união em `StatusTransacao`, em `src/domain/CartaoCredito.ts`, e converte esses valores para `Pago` e `Nao_Pago` nas tabelas. Não existe `PAID_ON_CREDIT`: o pagamento no crédito é representado por `status: PAID` e `transactionType: CREDIT`, com `creditCardUuid` quando associado a um cartão.

## Causa do erro no backend

O fluxo responsável é:

1. `presentation/controller/MonthController.java`, método `findBalance`, atende `GET /api/month/{uuid}/balance`.
2. `application/month/query/MonthBalanceQuery.java` busca o mês selecionado e os meses anterior e seguinte na mesma carteira e para o usuário autenticado.
3. `domain/model/MonthBalance.java`, métodos `calculate` e `totals`, calcula os valores.
4. `infrastructure/mappers/MonthBalanceMapper.java` converte o resultado para `application/dto/MonthBalanceDTO.java`.

Os caminhos acima são relativos a `backEnd/src/main/java/br/project/mywallet/`.

Em `MonthBalance.totals`, linhas 37 a 47, a variável `paid` só controla `receivedIncomeTotal`. Os ramos de despesas somam `DEBIT`, `CREDIT` e `INVESTMENT` independentemente do status. Alterar uma despesa entre `UNPAID` e `PAID` não muda essas somas.

As fórmulas atuais, após excluir `invoicePayment`, são:

```text
debitExpenseTotal = débitos do mês + créditos do mês anterior
creditExpenseTotal = créditos do mês
investmentTotal = investimentos do mês
expenseTotal = debitExpenseTotal + creditExpenseTotal + investmentTotal
availableBalance = incomeTotal - debitExpenseTotal
nextMonth.projectedBalance = receitas seguintes - débitos seguintes - créditos do mês
```

Todas as somas de despesas nessas fórmulas incluem pendências. `incomeTotal` inclui receitas recebidas e pendentes. `investmentTotal` também inclui pagos e pendentes e não é subtraído diretamente de `availableBalance` na implementação atual.

Por exemplo, com receita de R$ 5.000,00, apenas um débito pendente de R$ 500,00 e sem outros lançamentos ou crédito anterior, o algoritmo retorna `expenseTotal = 500` e `availableBalance = 4500`. Após marcar esse débito como pago, os dois valores permanecem iguais. Esse resultado decorre do código do backend, não de cache no frontend.

O teste existente `backEnd/src/test/java/br/project/mywallet/domain/model/MonthBalanceTest.java`, caso `calculate_ShouldSumDebitCreditAndInvestmentAndSubtractOnlyDebitFromIncome`, inclusive exige que `expenseTotal` e `availableBalance` permaneçam iguais após mudanças de status. Esse teste precisa acompanhar a mudança de regra.

## Alterações necessárias no backend

1. Separar os acumuladores de gastos realizados dos acumuladores de compromissos usados na projeção. Aplicar `Status.PAID` aos gastos realizados, incluindo `TransactionType.CREDIT`. Não aplicar um filtro global à lista do mês: despesas pendentes devem continuar nas tabelas e projeções.
2. Fazer `expenseTotal` representar exclusivamente despesas realizadas do período selecionado. Manter a exclusão de `invoicePayment` para não somar a compra e a quitação da fatura. O crédito do mês anterior já reconhecido como gasto não pode virar um novo gasto realizado no mês atual.
3. Atualizar `availableBalance` para acompanhar os gastos realizados e suas reversões, preservando os termos de receitas e investimentos da fórmula vigente. Garantir que trocar a forma de pagamento de uma mesma despesa paga entre débito e crédito não duplique o gasto.
4. Preservar a projeção com compromissos pendentes e a separação entre projeção e realizado. Apenas acrescentar `if (!paid) continue` em `totals` removeria pendências da projeção e descumpriria a CR.
5. Manter o escopo de carteira, proprietário e competência já aplicado por `MonthBalanceQuery`, inclusive na virada do ano. O DTO e a rota podem ser preservados.
6. Atualizar os testes de domínio e adicionar regressões de consulta e integração para persistência, reversões, crédito, investimentos, pagamentos de fatura e competências adjacentes.

Há uma divergência de fórmula a tratar explicitamente nessa implementação: o exemplo da CR subtrai investimentos de “Sobrou para o mês”, enquanto o código atual não faz essa subtração. Não se deve copiar a fórmula ilustrativa para o frontend nem alterar silenciosamente o tratamento dos investimentos. A mudança deve preservar esse componente conforme a seção 2.3 da CR e deixar a semântica dos campos do DTO e dos seus detalhamentos consistente.

### Crédito e faturas

`Transaction.validate` normaliza compras associadas a cartão para `PAID`. O editor de gastos mantém esse status e o rateio desabilita a alternância nessas compras. Transações legadas do tipo `CREDIT`, sem cartão, ainda podem alternar entre `PAID` e `UNPAID`. Os testes de alternância de crédito desta entrega exercitam esse contrato legado permitido, sem retirar as restrições de fatura.

`MonthBalance.totals` já ignora `transaction.isInvoicePayment()`, evitando somar diretamente o pagamento da fatura à compra. Entretanto, `calculate` acrescenta `prior.credit` ao débito atual. A compra aparece em `expenseTotal` no mês da compra e novamente no mês seguinte como débito. Essa reserva integra a política atual de projeção, mas precisa ficar separada dos gastos realizados para cumprir a CR. A correção não exige alterar fechamento, vencimento ou o ciclo de vida da fatura.

O endpoint de quitação é `PUT /api/credit-card/invoice/{uuid}/payment`, com `{ status: PAID | UNPAID }`. Seu efeito financeiro depende do cálculo do backend; a interface não soma nem subtrai localmente esse pagamento do balanço.

## Fluxo de atualização dos indicadores

1. O rateio prepara o payload completo existente, com `month.uuid` do mês selecionado, e envia `PUT /api/transaction/{uuid}`. O editor usa o mesmo endpoint para alterações de despesas existentes.
2. Durante o PUT, o controle de status fica desabilitado. A interface mantém os dados anteriores até receber a confirmação.
3. Em caso de sucesso, `transactionToView` usa a transação retornada pelo servidor e `adicionarEditarGastos` atualiza a lista no Redux. O callback `onTransactionsChanged` chama `reloadMonth` em `Resumo`.
4. `Resumo` refaz uma consulta de `GET /api/month/{uuid}` e uma de `GET /api/month/{uuid}/balance`. O estado compartilhado passa a conter as listas e os indicadores retornados. O fluxo também atualiza cartões e sinaliza a atualização da fatura.
5. `Balanco` exibe `expenseTotal` e `availableBalance` diretamente. Não existe soma local de despesas para substituir a resposta do balanço.
6. Se o PUT falhar, o status e os indicadores anteriores são mantidos e o erro aparece na interface. Se o PUT confirmar, mas o GET do balanço falhar, os indicadores são ocultados e a opção “Tentar novamente” consulta os dados sem repetir o PUT.
7. Ao mudar o UUID da rota, o balanço e as listas são limpos. O efeito de consulta descarta respostas antigas após a troca do mês. O UUID identifica a competência e a carteira no backend; não é usado o mês do relógio para consultar o balanço.

## Arquivos desta entrega

| Arquivo | Mudança |
| --- | --- |
| `src/pages/Mes/Resumo.balance.test.tsx` | Amplia testes de persistência, reversão, crédito legado, falhas e autoridade do servidor; corrige a expectativa de texto para o rótulo existente “Pago com crédito”; ajusta o teste de reabertura para passar no lint do arquivo |
| `docs/CR-031-balanco-mensal.md` | Registra diagnóstico, contratos, alterações necessárias no backend e resultados |
| `README.md` | Adiciona referência ao diagnóstico da CR |

## Validação

Os testes do frontend simulam respostas HTTP e validam sincronização e apresentação. Eles não comprovam que o backend já calcula os valores financeiros conforme a CR. Os snapshots retornados nos testes são deliberadamente diferentes da soma da lista para detectar cálculos locais indevidos.

Cobertura adicionada:

- Pagamento e reversão de despesas em débito e crédito legado, aguardando persistência, com uma consulta por endpoint mensal após cada sucesso.
- Bloqueio de envio duplicado enquanto o PUT está pendente.
- Preservação do status e dos indicadores quando o PUT falha, nos dois sentidos.
- Nova tentativa do balanço após sucesso do PUT e falha do GET, sem repetir a alteração.
- Uso do status e dos totais retornados pelo backend, inclusive quando os totais não mudam após o pagamento.
- Preservação de despesas pendentes nas tabelas e no gráfico diário e exclusão de pagamentos de fatura do total de consumo.
- Preservação do bloqueio de status das compras vinculadas a cartão.

As regressões existentes também cobrem erro inicial e nova tentativa do balanço, resposta de um mês anterior, reabertura da página, edição, exclusão e atualização após quitação ou reversão de fatura.

| Comando | Resultado |
| --- | --- |
| `npx tsc --noEmit` | Passou |
| `CI=true npm test -- --watchAll=false --runInBand` | 96 testes passaram e 1 falhou; 11 suítes passaram e 1 falhou |
| Suíte `src/pages/Mes/Resumo.balance.test.tsx` na execução completa | Todos os 17 testes passaram, incluindo 9 casos adicionados nesta entrega |
| `npx eslint src/pages/Mes/Resumo.balance.test.tsx --max-warnings=0` | Passou sem erros ou avisos |
| `npx eslint src --ext .ts,.tsx` | Falhou com 10 erros e 9 avisos em arquivos fora desta alteração |
| `npm run build` | Passou com avisos de código preexistente e ferramentas |
| `git diff --check` | Passou |

A execução anterior às alterações tinha 86 testes aprovados e 2 falhas. Uma delas era a expectativa do rótulo “Gastos no crédito”, corrigida nesta entrega para o texto existente “Pago com crédito”. A falha remanescente é `validates short passwords and mismatched confirmation before calling the API`, em `src/pages/Cadastro/Cadastro.test.tsx`: o teste espera uma política de 12 caracteres e 72 bytes, enquanto o formulário atual só exige 6 caracteres. O cadastro foi preservado por estar fora do escopo financeiro.

Os erros do lint global são preexistentes em `src/App.test.tsx`, `src/components/ParcelasGastosDialog.test.tsx` e `src/pages/Cadastro/Cadastro.test.tsx`. Os avisos incluem imports e funções não utilizados em arquivos não alterados. O build também avisa sobre código não utilizado em `Cadastro.tsx` e `Carteira.tsx`, a base de navegadores e o preset Babel do Create React App. Nenhuma dependência foi adicionada para silenciar esses avisos.

Não foi executada uma integração autenticada com a API nem a suíte Java do backend. A causa foi identificada no código e nos testes existentes do backend; os resultados financeiros reais precisam ser verificados depois da correção da API.

## Critérios de aceite

| Critério | Resultado |
| --- | --- |
| Somente pagas ou pagas no crédito entram nos realizados | Pendente da correção do backend |
| Pendentes não incrementam os realizados | Pendente da correção do backend |
| Alteração de status atualiza automaticamente o balanço | Consultas automáticas verificadas no frontend; valores corretos dependem do backend |
| “Sobrou para o mês” acompanha os gastos | Atualização do DTO verificada; recálculo financeiro pendente no backend |
| Reversão recalcula os indicadores | Sincronização nos dois sentidos verificada; cálculo pendente no backend |
| Alternância entre pago e pago no crédito não duplica valores | Não há enum distinto; mudança de tipo e contabilização devem ser validadas no backend |
| Não exige recarregar a página | Verificado com respostas HTTP simuladas |
| Valores consistentes após recarregar | Frontend refaz a consulta; regra financeira persistida exige validação integrada com a API corrigida |
| Sem duplicidade de crédito | Frontend exclui fatura do consumo e usa o DTO; crédito anterior no realizado depende do ajuste descrito |
| Erros tratados | Verificados PUT, consulta e nova tentativa; estado anterior preservado na falha do PUT |
| Demais funcionalidades financeiras preservadas | Código de produção preservado; testes financeiros executados |
| Testes, lint e build com sucesso | Resultado detalhado na validação; falhas globais preexistentes impedem aceite integral |

A CR não está integralmente concluída: sua correção principal deve ocorrer no backend e ser validada com dados persistidos na API. Não foi criada uma compensação financeira no frontend.
