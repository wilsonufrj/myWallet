# Deploy em containers

São usadas imagens separadas para backend (Java 17) e frontend (React compilado
e servido pelo Nginx). O Nginx encaminha `/api/` ao backend; o navegador usa a
mesma origem para a tela, a API e os cookies. Não é necessário recompilar o
frontend quando o domínio muda.

Requisitos: Docker Engine com Docker Compose v2 ou superior, Git e OpenSSL.
Os comandos abaixo partem da raiz do repositório.

## Ambientes e dados

| Ambiente | Compose | Projeto Docker | Banco/usuário padrão | Volume PostgreSQL | Acesso |
| --- | --- | --- | --- | --- | --- |
| Desenvolvimento | `compose.dev.yaml` | `mywallet-dev` | `mywallet_dev` | `mywallet-dev_postgres_data` | Frontend `localhost:3000`, API `localhost:8082`, banco `127.0.0.1:5433` |
| Produção | `compose.yaml` | `mywallet-prod` | `mywallet_prod` | `mywallet-prod_postgres_data` | Domínio HTTPS, portas 80 e 443 |

Cada projeto cria suas próprias redes, containers e volumes. Produção não publica
as portas do PostgreSQL nem do backend. Os dois ambientes podem coexistir no
mesmo servidor. Não altere os nomes dos projetos para o mesmo valor com `-p`.
Não combine os arquivos com dois argumentos `-f`: eles são ambientes completos.

O PostgreSQL 15 é compatível com o Flyway usado pela aplicação. As migrações
executam ao iniciar o backend, antes da validação do esquema pelo Hibernate.
O perfil Maven `container` exclui as migrações de demonstração de
`db/migration/insert` do JAR; os containers começam sem a conta `admin/admin`
e sem dados de exemplo. Cadastre seu usuário pela interface. Os testes continuam
validando também as migrações de demonstração fora desse perfil.

Os volumes novos começam vazios; os bancos anteriores não são copiados.
Não reutilize diretamente um banco que já executou as migrações de demonstração:
as versões 6 e 17 deixam de estar no JAR dos containers e o Flyway pode acusar
migrações ausentes. Planeje a importação dos dados antes dessa troca.
Os Composes antigos em `backEnd/` são legados; use os arquivos da raiz.

## Desenvolvimento

```sh
bash scripts/init-env.sh dev
docker compose --env-file .env.dev -f compose.dev.yaml up -d --build --wait
docker compose --env-file .env.dev -f compose.dev.yaml logs -f backend frontend
```

O script cria `.env.dev` com senha aleatória. Ele preserva arquivos existentes.
Edite as portas no arquivo se já estiverem ocupadas. Este ambiente usa o frontend
compilado; após mudar o código, execute novamente `up -d --build --wait`.
Para desenvolvimento com atualização automática, rode `npm start` em
`frontEnd/mywallet`, com `REACT_APP_API_URL=http://localhost:8082`; o backend
e o banco podem continuar nos containers. O perfil Spring `dev` permite HTTP
e cria chaves JWT temporárias, invalidando os access tokens após reiniciar.

```sh
docker compose --env-file .env.dev -f compose.dev.yaml down
```

`down` preserva o volume do banco. Adicionar `--volumes` apaga os dados.

## Pipeline e tags independentes

O workflow `.github/workflows/containers.yml` executa em PRs e pushes para
`main`, `master` e `develop`, e também manualmente. Ele valida os Composes,
executa os testes do frontend e do backend, incluindo integração com um
PostgreSQL efêmero exclusivo de CI, e constrói as duas imagens.

Ao receber uma tag, valida a versão declarada em `pom.xml` ou `package.json`
e publica somente a imagem daquele componente, após os testes de ambos passarem:

| Tag Git | Imagem publicada |
| --- | --- |
| `backend/v1.0.0` | `ghcr.io/wilsonufrj/mywallet-backend:1.0.0` |
| `frontend/v1.0.0` | `ghcr.io/wilsonufrj/mywallet-frontend:1.0.0` |

Cada imagem também recebe a tag `sha-<commit completo>` e metadados do commit.
Não há publicação de `latest` nem deploy automático no servidor.
O workflow usa `GITHUB_TOKEN` com `packages: write`; não exige senha do Docker Hub.
Habilite GitHub Actions e permita a publicação de packages nas configurações
do repositório/organização. Se os packages já existirem, vincule-os ao repositório
e conceda acesso ao workflow. Veja a [documentação de publicação do GitHub](https://docs.github.com/en/actions/tutorials/publish-packages/publish-docker-images).

Para publicar a primeira release depois que o commit e as tags existirem:

```sh
git push origin develop
git push origin backend/v1.0.0 frontend/v1.0.0
```

Para futuras releases, atualize e commite a versão apenas do componente alterado
(`backEnd/pom.xml` ou `frontEnd/mywallet/package.json` e `package-lock.json`),
execute os testes, crie uma tag anotada e envie-a. Por exemplo:

```sh
git tag -a backend/v1.0.1 -m 'Backend 1.0.1'
git push origin backend/v1.0.1
```

As tags apontam para commits do monorepo; os prefixos identificam o componente.
Não reutilize uma versão já publicada nem force tags existentes.

## Produção

1. Aponte o DNS de um domínio para o servidor e libere TCP 80 e 443.
2. Aguarde a publicação das duas imagens pelo pipeline.
3. Prepare a configuração e as chaves no servidor:

```sh
bash scripts/init-env.sh prod
```

Edite `.env.prod`: configure `PUBLIC_DOMAIN` com o domínio real, sem `https://`
nem caminho; confira `IMAGE_PREFIX`, `BACKEND_VERSION` e `FRONTEND_VERSION`.
O script cria uma senha forte e um par RSA de 3072 bits em `.secrets/prod`.
`.env.*` e `.secrets/` são ignorados pelo Git. As chaves são montadas como
Compose secrets e não entram na imagem. A pasta das chaves tem permissão 700;
os arquivos precisam ser legíveis pelo usuário sem privilégios do backend.
O script preserva as chaves existentes: mantenha backup para os reinícios.
Se mudar `JWT_SECRETS_DIR`, provisione o par RSA nesse diretório manualmente.

Para imagens privadas, autentique-se no servidor com um token GitHub que tenha
`read:packages` (cole o token na entrada de senha):

```sh
docker login ghcr.io -u SEU_USUARIO_GITHUB
```

```sh
docker compose --env-file .env.prod -f compose.yaml pull
docker compose --env-file .env.prod -f compose.yaml up -d --wait
docker compose --env-file .env.prod -f compose.yaml ps
docker compose --env-file .env.prod -f compose.yaml logs -f backend gateway
```

Acesse `https://SEU_DOMINIO`. O Caddy obtém e renova o certificado automaticamente
e redireciona HTTP para HTTPS. DNS e acesso externo às portas 80/443 precisam
funcionar para a emissão. Os certificados ficam no volume `caddy_data`.
O perfil `prod` mantém cookies `Secure`; HTTPS faz parte deste deploy.

O banco deve ficar saudável antes de iniciar o backend; o frontend aguarda o
endpoint público de CSRF do backend retornar HTTP 200. O Nginx possui healthcheck
próprio. Essa ordem usa [`depends_on` e `service_healthy`](https://docs.docker.com/compose/how-tos/startup-order/).
`up --wait` confirma os containers; confira também o domínio com
`curl --fail https://SEU_DOMINIO/healthz` e
`curl --fail https://SEU_DOMINIO/api/auth/csrf` para validar HTTPS e proxy.

## Atualização, rollback e backup

Antes de atualizar o backend, faça backup do banco:

```sh
docker compose --env-file .env.prod -f compose.yaml exec -T db \
  sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > mywallet-prod.dump
```

Guarde o dump e as chaves fora do servidor. Edite somente a versão desejada
em `.env.prod`, então execute `pull` e `up -d --wait` novamente.
Isso substitui os containers e preserva o volume do PostgreSQL.
Haverá uma breve indisponibilidade na substituição dos containers.

Para retornar a uma imagem anterior, restaure a versão anterior no `.env.prod`
e repita os comandos. Migrações Flyway não são revertidas ao voltar uma imagem;
verifique compatibilidade ou restaure o backup em um banco novo antes do rollback.
Não altere só `DB_PASSWORD` em um volume já inicializado: a mudança também exige
alterar a senha do usuário dentro do PostgreSQL.

Se usar a integração opcional de IA, configure `MYWALLET_AI_URL` com um endereço
alcançável pelo backend e `MYWALLET_AI_TOKEN` nos arquivos locais de ambiente.
`localhost` dentro do container aponta para o próprio container.

## Validação da release 1.0.0

Em 07/12/2026, foram aprovados 381 testes do backend com Java 17 e PostgreSQL
isolado, sem testes ignorados, e 117 testes do frontend. As duas imagens foram
construídas e os dois Composes iniciaram com os serviços saudáveis.
Também foram verificados SPA, proxy da API, CSRF, cadastro, limites de senha,
login, JWT, rotação de refresh token e logout, em HTTP de desenvolvimento e
HTTPS local de produção com certificado validado e cookies `Secure`.
Os bancos foram confirmados como distintos e sem a conta de demonstração.
O workflow passou pelo `actionlint` e ambos os Composes por `config --quiet`.

A preparação da release corrigiu a validação de senha para respeitar o contrato
já documentado (mínimo de 12 caracteres e máximo de 72 bytes UTF-8), com testes
de regressão. Dois testes de migração também passaram a selecionar seus próprios
dados, evitando colisões com as projeções de demonstração de 2027.
As orientações locais consultadas foram `backEnd/AGENTS.md`,
`backEnd/.ia/agents/novas-features.md` e a skill
`backEnd/.ia/skills/criar-entidades-controllers/SKILL.md`.

A publicação remota depende do envio do commit e das tags. A emissão de um
certificado público depende do domínio e do servidor configurados para produção;
a validação local usou a autoridade de certificação interna do Caddy.
