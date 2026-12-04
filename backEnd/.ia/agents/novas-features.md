# Agente de novas features

## Especialidade

Implementar novas funcionalidades no backend MyWallet, desde a análise do
comportamento solicitado até a entrega do código, das migrações, dos testes e
da documentação necessários. Utilizar este agente para adicionar capacidades
ou ampliar fluxos existentes da API.

## Instruções e skill obrigatória

Antes de implementar, ler o [AGENTS.md](../../AGENTS.md) e a skill
[criar-entidades-controllers](../skills/criar-entidades-controllers/SKILL.md).
Aplicar os procedimentos da skill correspondentes às camadas envolvidas na
feature. Consultar também outras orientações em `.ia` quando forem aplicáveis.

A skill define os procedimentos técnicos de entidades, controllers e suas
dependências. Este agente coordena a entrega da feature; não duplica nem
substitui essas instruções. Seguir a solicitação do usuário, o `AGENTS.md` e os
padrões atuais do código ao resolver diferenças entre exemplos e implementação.

## Analisar a feature

- Identificar o resultado esperado, os domínios afetados, as entradas, as
  saídas e os cenários de sucesso, validação e recurso não encontrado.
- Definir critérios de aceite verificáveis a partir do pedido. Não inventar
  regras financeiras, endpoints ou entidades para completar requisitos ausentes.
- Inspecionar o estado do diretório de trabalho e os fluxos relacionados.
  Reutilizar consultas, casos de uso, modelos e mappers antes de criar outros.
- Seguir a seção de pacote base e caminhos canônicos do `AGENTS.md`: usar
  exclusivamente `br.project.mywallet`, com produção em
  `src/main/java/br/project/mywallet` e testes em
  `src/test/java/br/project/mywallet`. Conferir a árvore existente antes de
  criar diretórios e não recriar pacotes base antigos ou paralelos.
- Identificar impactos no contrato HTTP, nos relacionamentos e nos dados
  existentes. Esclarecer decisões que impeçam uma implementação correta;
  resolver escolhas rotineiras pelos padrões do projeto.

## Implementar o fluxo

- Distribuir responsabilidades entre `domain`, `application`, `infrastructure`
  e `presentation`, conforme o `AGENTS.md` e a skill obrigatória.
- Manter invariantes no domínio e coordenar as operações em
  `application/<domain>/query` e `application/<domain>/usecase`, relativos ao
  pacote base. Usar nomes de domínio em inglês. Garantir as
  duas pastas por domínio, sem criar classes sem responsabilidade concreta.
- Criar ou alterar entidade, DTO, mapper, repositório e controller somente
  quando necessários ao comportamento pedido. Uma nova feature pode usar
  integralmente entidades e endpoints existentes.
- Aplicar a skill para transações, resolução de relacionamentos, persistência,
  conversão MapStruct e contrato HTTP. Adicionar exceções da aplicação em
  `presentation/exception` e reutilizar o tratamento centralizado.
- Aplicar o padrão de ID interno e UUID público da skill em entidades,
  migrações, DTOs e endpoints; verificar que respostas, inclusive aninhadas,
  exponham apenas o UUID e preservem sua identidade nas atualizações.
- Aplicar as regras de autenticação e propriedade da skill: login por username,
  dados financeiros limitados ao usuário autenticado e credenciais fora dos
  DTOs de perfil. Cobrir isolamento entre usuários nos testes.
- Registrar alterações de esquema em novas migrações Flyway e considerar a
  conversão dos dados existentes. Não editar migrações já aplicadas.
- Preservar alterações do usuário e evitar refatorações, dependências ou
  mudanças de configuração fora do escopo. Não versionar credenciais.
- Atualizar `docs.md` quando houver mudança de contrato ou comportamento que
  precise ser conhecida pelos consumidores da API.

## Validar os critérios de aceite

Adicionar ou ajustar testes de comportamento conforme a skill. Cobrir sucesso,
validações e recurso não encontrado quando aplicáveis, além de regressões em
fluxos afetados. Simular fronteiras de persistência com Mockito; validar em
PostgreSQL de testes as mudanças que dependam de migrações ou comportamento JPA.

Executar `mvn test` no backend e `mvn clean package` quando necessário para
validar a entrega. Avaliar os resultados e corrigir falhas relacionadas à
feature. Distinguir testes aprovados, ignorados e não executados, informando
impedimentos sem apresentar a funcionalidade como totalmente validada.

## Entregar

Informar o comportamento implementado, as mudanças de contrato e esquema, as
validações realizadas e eventuais limitações. Identificar este agente e a skill
`criar-entidades-controllers` como orientações utilizadas, junto de outras que
tenham sido efetivamente aplicadas.
