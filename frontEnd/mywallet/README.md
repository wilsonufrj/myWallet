# MyWallet — frontend

O login acompanha o contrato do backend em `backEnd`:

- Obtém CSRF em `GET /api/auth/csrf` antes dos POSTs de autenticação.
- Envia `{ username, password }` para `POST /api/auth/login` e consulta o perfil em `GET /api/auth/me`.
- Mantém o access token em memória e envia `Authorization: Bearer` pelo cliente `src/services/api.ts`.
- Restaura a sessão ao abrir/recarregar a aplicação e renova o token em `POST /api/auth/refresh`, usando o cookie HttpOnly do backend.
- Encerra a sessão em `POST /api/auth/logout` e limpa os dados do usuário no Redux.

A URL da API é `http://localhost:8082` por padrão. Para alterá-la, copie `.env.example` para `.env.local`, ajuste `REACT_APP_API_URL` (sem `/api`) e reinicie o frontend. No backend, `AUTH_ALLOWED_ORIGINS` deve incluir a origem do frontend (`http://localhost:3000` por padrão). Em desenvolvimento HTTP, use o perfil `dev`, que configura `AUTH_SECURE_COOKIES=false`; em produção HTTPS, mantenha cookies seguros. Frontend e API precisam estar no mesmo site para os cookies `SameSite=Lax` do backend.

As rotas de carteiras e meses usam `/api/wallet` e `/api/month`, UUIDs e os campos JSON em inglês definidos pelos DTOs do backend. A propriedade da carteira é determinada pelo usuário autenticado.

Validação: `npx tsc --noEmit`, `CI=true npm test -- --watchAll=false --runInBand` e `npm run build`. Os testes automatizados simulam as respostas HTTP; a integração com cookies/CORS deve ser validada também com a API em execução.

O [diagnóstico da CR-031](docs/CR-031-balanco-mensal.md) descreve o erro de contabilização dos gastos no endpoint de balanço mensal, a correção necessária no backend e a validação da sincronização no frontend.

No balanço mensal, gastos e investimentos contam somente quando pagos, incluindo compras pagas com crédito. Investimentos pagos reduzem “Sobrou para o mês” e a previsão do mês seguinte quando pertencem àquele mês. Os cartões usam os totais retornados pela API, sem descontar investimentos novamente no frontend. O gráfico diário também considera apenas pagamentos; lançamentos pendentes continuam visíveis em Planilhas e Rateio.

## Getting Started with Create React App

This project was bootstrapped with [Create React App](https://github.com/facebook/create-react-app).

## Available Scripts

In the project directory, you can run:

### `npm start`

Runs the app in the development mode.\
Open [http://localhost:3000](http://localhost:3000) to view it in the browser.

The page will reload if you make edits.\
You will also see any lint errors in the console.

### `npm test`

Launches the test runner in the interactive watch mode.\
See the section about [running tests](https://facebook.github.io/create-react-app/docs/running-tests) for more information.

### `npm run build`

Builds the app for production to the `build` folder.\
It correctly bundles React in production mode and optimizes the build for the best performance.

The build is minified and the filenames include the hashes.\
Your app is ready to be deployed!

See the section about [deployment](https://facebook.github.io/create-react-app/docs/deployment) for more information.

### `npm run eject`

**Note: this is a one-way operation. Once you `eject`, you can’t go back!**

If you aren’t satisfied with the build tool and configuration choices, you can `eject` at any time. This command will remove the single build dependency from your project.

Instead, it will copy all the configuration files and the transitive dependencies (webpack, Babel, ESLint, etc) right into your project so you have full control over them. All of the commands except `eject` will still work, but they will point to the copied scripts so you can tweak them. At this point you’re on your own.

You don’t have to ever use `eject`. The curated feature set is suitable for small and middle deployments, and you shouldn’t feel obligated to use this feature. However we understand that this tool wouldn’t be useful if you couldn’t customize it when you are ready for it.

## Learn More

You can learn more in the [Create React App documentation](https://facebook.github.io/create-react-app/docs/getting-started).

To learn React, check out the [React documentation](https://reactjs.org/).


### Balanço anual e análise da IA

A tela de meses por ano apresenta a estimativa atualizada e o realizado dos
meses encerrados, com ganhos brutos, gastos, investimentos e ganho líquido.
O gráfico traz os 12 meses e uma tabela acessível. A estimativa usa realizado
nos meses anteriores e planejado no mês atual e futuros, pelo calendário de
São Paulo. Ganho líquido desconta gastos e investimentos; cartão entra uma
vez, no mês da compra/parcela. A tela mensal mantém seus indicadores anteriores
e acrescenta o comparativo planejado/realizado.

O painel de IA solicita automaticamente análise ao backend, que reutiliza o
cache quando o contexto não mudou. Retorno à página, alterações financeiras e
virada de mês atualizam os dados. Falhas da IA não impedem o balanço e permitem
nova tentativa. Textos do serviço são renderizados sem HTML.

Configurar no **backend** `MYWALLET_AI_URL` com a URL completa do POST do serviço
externo e, se necessário, `MYWALLET_AI_TOKEN` com a credencial desse serviço.
Nenhuma chave de IA pertence às variáveis `REACT_APP_*`. O contrato JSON,
endpoints e a migração V20 estão documentados em `../../backEnd/docs.md`.
Sem serviço externo configurado, o painel informa indisponibilidade.
