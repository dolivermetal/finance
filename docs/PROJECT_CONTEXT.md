# Contexto do projeto Finance

> Documento de referência para humanos e agentes. Fatos verificados no código em 2026-12-05.
> Regras operacionais ficam em `AGENTS.md`. Este arquivo explica o "porquê" e o "onde".

## 1. Resumo executivo

O Finance é uma API REST de gestão financeira pessoal. Ela cadastra pessoas, contas, cartões de crédito, transações, extratos e registros de outbox. O projeto é um monorepo Gradle com dois módulos ativos:

- `finance-core`: domínio, serviços, entidades JPA, repositórios e scripts SQL.
- `finance-api`: aplicação Spring Boot, controllers REST, formulários, respostas e segurança JWT.

O fluxo principal é:

```text
Cliente HTTP
  -> Controller (finance-api)
  -> Form/Response (adapters)
  -> Service (finance-core)
  -> Repository
  -> Entidade JPA
  -> PostgreSQL
```

Há autenticação JWT com refresh token em cookie. Não há permissionamento por dono, rate limiting,
mensageria ativa, migração automática de banco nem endpoints para todos os conceitos do domínio. O
detalhe da autenticação fica em `docs/AUTH.md`.

## 2. Stack verificada

| Item | Versão/configuração | Evidência |
| --- | --- | --- |
| Java | 26 | `finance-core/build.gradle.kts`, `finance-api/build.gradle.kts` |
| Gradle | 9.4.1, Kotlin DSL | `gradle/wrapper/gradle-wrapper.properties` |
| Spring Boot | 4.0.5 | ambos os `build.gradle.kts` |
| Web | Spring Web MVC | `spring-boot-starter-web` |
| Persistência | Spring Data JPA / Hibernate | `spring-boot-starter-data-jpa` |
| Segurança | Spring Security + OAuth2 Resource Server | `spring-boot-starter-security`, `spring-boot-starter-oauth2-resource-server` |
| Token | JWT HS256, access 15 min, refresh 7 dias | `JwtService`, `AuthService`, `SecurityConfig` |
| Hash de senha | BCrypt custo 12 | `BcryptPasswordHasher` |
| Banco principal | PostgreSQL | `finance-core/src/main/resources/application.yml` |
| Driver Oracle | `ojdbc11:23.26.1.0.0` declarado | `finance-core/build.gradle.kts` |
| Lombok | 1.18.44 | ambos os `build.gradle.kts` |
| Testes | JUnit 6.0.3, Mockito 5.23.0 | ambos os `build.gradle.kts` |
| Testes de API | REST Assured 6.0.0, WireMock 3.13.2, H2 2.4.240 | `finance-api/build.gradle.kts` |
| Qualidade | PMD 7.23.0, Checkstyle 13.4.0 | ambos os `build.gradle.kts` |
| Migração | Manual, sem Flyway/Liquibase | nenhuma dependência ou configuração encontrada |
| Mensageria | Kafka apenas no Docker Compose | `docker-compose.yml`; aplicação sem dependência Kafka |

Observação: o driver Oracle é declarado, mas não há configuração ativa de datasource Oracle. Existe um script Oracle separado em `finance-core/src/main/resources/migration/oracle/V1_create.sql`.

## 3. Estrutura de diretórios

```text
finance/
├── finance-core/                  # domínio, serviços, JPA, repositórios, SQL
│   ├── src/main/java/br/com/doliver/
│   │   ├── domain/                # interfaces de domínio + enums
│   │   ├── database/entity/       # entidades JPA
│   │   ├── database/repository/   # repositórios Spring Data
│   │   └── service/               # regras de aplicação e auth
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   ├── database-user-creation.sql
│   │   └── migration/{postgres,oracle}/V1_create.sql, V2_auth.sql
│   └── src/test/java/br/com/doliver/
│       ├── factory/               # fábricas de teste
│       └── service/               # testes unitários
├── finance-api/                   # API REST
│   ├── src/main/java/br/com/doliver/
│   │   ├── ApiApplication.java
│   │   ├── config/                # SecurityConfig, ApiConfig
│   │   ├── controller/            # Person, Account, Outbox, Auth
│   │   ├── security/              # JWT, cookie de refresh, entry point
│   │   └── dto/{form,response}/   # contratos HTTP
│   ├── src/main/resources/application.yml
│   └── src/test/java/br/com/doliver/
│       ├── config/                # IntegrationTestConfig
│       ├── controller/            # testes REST Assured
│       └── factory/               # fábricas de formulários
├── application/                   # código órfão, fora do settings.gradle.kts
├── config/                        # PMD, Checkstyle, SpotBugs
├── docs/                          # diagramas e este documento
├── docker-compose.yml             # PostgreSQL + infraestrutura Kafka
├── settings.gradle.kts            # inclui apenas finance-core e finance-api
├── AGENTS.md                      # steering operacional para agentes
└── build.gradle.bkp               # build Groovy legado, não usado
```

Fatos importantes:

- Não existe `build.gradle.kts` na raiz. Cada módulo declara seus plugins e dependências.
- `application/` não está incluído em `settings.gradle.kts`; o `KafkaConfig` ali é um esqueleto vazio.
- `build.gradle.bkp` é um build Groovy antigo, com versões de Spring Boot 2.6.7; não é usado pelo Gradle atual.
- `docs/finance.xml` é um diagrama draw.io, não uma fonte executável.

## 4. Arquitetura em camadas

### 4.1 Regras de camada

1. **Domínio** (`br.com.doliver.domain`): interfaces como `Person`, `Account`, `CreditCard`, `Transaction`, `Statement` e `Outbox`. Não dependem de Spring.
2. **Entidades JPA** (`br.com.doliver.database.entity`): implementam as interfaces de domínio. Concentram mapeamento e validação básica no construtor.
3. **Repositórios** (`br.com.doliver.database.repository`): interfaces Spring Data JPA. Não há mais implementações com `EntityManager`.
4. **Serviços** (`br.com.doliver.service`): orquestram repositórios e regras de aplicação. Recebem e devolvem interfaces de domínio. `AuthService` e `RefreshTokenManager` concentram autenticação.
5. **Controllers** (`br.com.doliver.controller`): convertem HTTP em `Form`, chamam serviços e convertem o domínio em `Response`.
6. **Form/Response** (`br.com.doliver.dto`): `Form` implementa a interface de domínio por meio de um `record` adapter privado; `Response` é um DTO de saída somente leitura.

### 4.2 Fluxo de uma requisição

Exemplo: `POST /accounts`.

```text
AccountController.create(AccountForm)
  -> form.asAccount()                  # AccountFormToAccountAdapter implements Account
  -> AccountService.create(account, personCode)
  -> PersonSpringDataRepository.findByCode(personCode)   # busca a pessoa
  -> new AccountEntity(account, personEntity)   # valida alias, person, code
  -> AccountRepository.save(entity)
  -> new AccountResponse(account)               # DTO de saída
```

### 4.3 Tratamento de erros

- Não há `@ControllerAdvice` nem handler global.
- Cada controller usa `try/catch` local.
- `IllegalArgumentException` normalmente vira `400 Bad Request` em `PersonController` e `AccountController`.
- `AuthController` mapeia validação para `400`, credencial inválida para `401`, login duplicado para `409`, CSRF ausente para `403` e erro inesperado para `500`.
- Rotas protegidas sem token válido recebem `401` do `RestAuthenticationEntryPoint`.
- `OutboxController` não trata `IllegalArgumentException`; qualquer erro vira `500 Internal Server Error`.
- `EntityNotFoundException` em `OutboxService.find` não é tratada como `404`; o catch genérico do controller devolve `500`.
- UUID inválido em `GET /persons/{code}` ou `GET /accounts/{code}` lança `IllegalArgumentException` dentro do serviço e vira `500`.

## 5. Modelo de domínio

### 5.1 Entidades e relações

| Conceito | Interface | Entidade | Campos principais | Relações |
| --- | --- | --- | --- | --- |
| Pessoa | `Person` | `PersonEntity` | `id`, `code` (UUID), `name`, `creationDate` | 1:N contas, 1:N cartões |
| Conta | `Account` | `AccountEntity` | `id`, `code` (UUID), `alias`, `person`, `creationDate` | N:1 pessoa, 1:N extratos |
| Cartão | `CreditCard` | `CreditCardEntity` | `id`, `code` (UUID), `alias`, `brand`, `person`, `creationDate` | N:1 pessoa, 1:N extratos |
| Transação | `Transaction` | `TransactionEntity` | `id`, `code` (UUID), `referenceDate`, `amount`, `category`, `description`, `creationDate`, `updateDate` | 1:N extratos |
| Extrato | `Statement` | `StatementEntity` | `id`, `code` (UUID), `account`, `creditCard`, `referenceDate`, `balance`, `transaction`, `creationDate` | N:1 conta, cartão e transação |
| Outbox | `Outbox` | `OutboxEntity` | `id`, `code` (UUID), `topic`, `metadata`, `integrationStatus`, `creationDate`, `updateDate` | Sem relação JPA |
| Credencial | `Credential` | `CredentialEntity` | `id`, `personId`, `login`, `passwordHash`, `active`, `creationDate`, `updateDate` | 1:1 pessoa (FK por ID) |
| Refresh token | `RefreshToken` | `RefreshTokenEntity` | `id`, `tokenHash`, `family`, `credentialId`, `expiration`, `revocationDate`, `creationDate` | N:1 credencial (FK por ID) |

```text
Person 1 --- N Account
Person 1 --- N CreditCard
Person 1 --- 1 Credential
Credential 1 --- N RefreshToken
Account 1 --- N Statement
CreditCard 1 --- N Statement
Transaction 1 --- N Statement
Outbox (evento de integração, sem FK)
```

Ponto importante: `Transaction` **não** referencia `Account` nem `CreditCard`. A ligação com conta ou cartão acontece via `Statement`. Os testes de `TransactionServiceTest` mencionam conta/cartão, mas o domínio atual não tem esses campos.

### 5.2 Categorias

`Category` é um enum com valores como `AUTOMOBILE`, `BAR`, `BILLS`, `BUY`, `FOOD`, `FUEL`, `HEALTH_CARE`, `HOME`, `INVESTMENT`, `MARKET`, `OTHERS`, `PERSONAL_CARE`, `PET_CARE`, `TAXES`, `TRANSFER`, `TRANSPORT`, `TRAVEL`. Cada valor tem um nome de exibição.

### 5.3 Validação atual

| Entidade | Regras no construtor | Defaults |
| --- | --- | --- |
| `PersonEntity` | `name` não nulo/vazio; `code` não nulo | Nenhum |
| `AccountEntity` | `alias` não nulo/vazio; `person` não nulo; `code` não nulo | Nenhum |
| `CreditCardEntity` | `alias` não nulo/vazio; `person` não nulo | Nenhum; `code` não é validado |
| `TransactionEntity` | `amount` não nulo e > 0; `description` não nula/vazia | `code` UUID aleatório; `category` = `OTHERS` |
| `OutboxEntity` | `topic` não nulo/vazio; `metadata` não nula/vazia | `code` UUID aleatório; `integrationStatus` = `"W"` |
| `CredentialEntity` | `personId`, `login` e `passwordHash` não nulos/vazios | `active` = `"Y"` no construtor de criação |
| `RefreshTokenEntity` | `tokenHash`, `family`, `credentialId` e `expiration` não nulos/vazios | Nenhum |
| `StatementEntity` | Nenhuma validação | Nenhum |

As validações lançam `IllegalArgumentException`. Não há Bean Validation (`@Valid`, `@NotNull`) nos DTOs.

## 6. Persistência e schema

### 6.1 Configuração

`finance-core/src/main/resources/application.yml` define:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/finance?currentSchema=finance
    username: finance_adm
    password: finance_adm1234
    driver-class-name: org.postgresql.Driver
  jpa:
    open-in-view: false
    show-sql: true
    database-platform: org.hibernate.dialect.PostgreSQLDialect
```

As credenciais são de desenvolvimento. O schema é `finance`. O banco e o usuário são criados manualmente por `database-user-creation.sql`.

### 6.2 Tabelas

O script PostgreSQL `migration/postgres/V1_create.sql` cria:

- `finance.person`
- `finance.account`
- `finance.credit_card`
- `finance.transaction`
- `finance.statement`
- `finance.outbox`

O script `migration/postgres/V2_auth.sql` adiciona:

- `finance.credential`
- `finance.refresh_token`

Padrões de nomenclatura:

| Prefixo | Significado | Exemplo |
| --- | --- | --- |
| `idt_` | identificador surrogate | `idt_person` |
| `cod_` | código único UUID | `cod_person` |
| `nam_` | nome/apelido | `nam_person`, `nam_alias` |
| `dat_` | data/timestamp | `dat_creation` |
| `ind_` | indicador/status | `ind_integration_status` |
| `num_` | valor numérico | `num_amount`, `num_balance` |
| `des_` | descrição | `des_transaction` |
| `jsn_` | JSON serializado | `jsn_metadata` |

Credenciais e refresh tokens seguem os mesmos prefixos: `des_login` e `des_password_hash` para a
credencial; `cod_token_hash` e `cod_family` para o refresh token.

UUIDs são armazenados como `varchar(40)` no PostgreSQL, não como tipo `uuid` nativo. Todas as entidades com `cod_*` UUID — `PersonEntity`, `AccountEntity`, `CreditCardEntity`, `TransactionEntity`, `OutboxEntity` e `StatementEntity` — usam `@JdbcTypeCode(SqlTypes.VARCHAR)` para alinhar o mapeamento ao schema manual.

### 6.3 Migrações

- Não há Flyway, Liquibase nem `spring.sql.init`.
- `V1_create.sql` é manual e começa com `drop table if exists` para `statement`, `transaction`, `account`, `credit_card`, `person` e `outbox`. Executá-lo apaga dados.
- `V2_auth.sql` cria `credential` e `refresh_token`. Ele deve rodar depois do `V1_create.sql`.
- Existe um script Oracle separado por versão, com schema `finance_adm`, sequences, synonyms e tablespaces. Ele não é executado pela aplicação.
- O script Oracle e o PostgreSQL divergem em tipos e tamanhos. Exemplo: `ind_integration_status` é `bpchar(1)` no PostgreSQL e `varchar2(20)` no Oracle.

### 6.4 Testes de persistência

Os testes de API usam H2 em memória:

```yaml
spring:
  datasource:
    url: jdbc:h2:mem:anticipation_data_service;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;...
  jpa:
    hibernate:
      ddl-auto: create-drop
    database-platform: org.hibernate.dialect.H2Dialect
```

O H2 não substitui um PostgreSQL real. Tipos, constraints, sequences e comportamento de dialeto podem divergir.

## 7. API REST

### 7.1 Endpoints

Todas as rotas abaixo exigem `Authorization: Bearer <access token>`, exceto as rotas `/auth/*`.

| Método | Caminho | Corpo/entrada | Sucesso | Erros observáveis | Observações |
| --- | --- | --- | --- | --- | --- |
| POST | `/auth/register` | `RegisterForm`: `name`, `login`, `password` | 201 + `PersonResponse` | 400 para validação; 409 para login duplicado | Não autentica automaticamente |
| POST | `/auth/login` | `LoginForm`: `login`, `password` | 200 + `TokenResponse` e `Set-Cookie` | 400 para entrada inválida; 401 para credencial inválida | Refresh token só no cookie |
| POST | `/auth/refresh` | Cookie de refresh + `X-Requested-With` | 200 + `TokenResponse` e `Set-Cookie` | 401 para token inválido/expirado/reusado; 403 sem header CSRF | Rotação estrita |
| POST | `/auth/logout` | Cookie de refresh + `X-Requested-With` | 204 e cookie limpo | 403 sem header CSRF | Funciona com access token expirado |
| POST | `/persons` | `PersonForm`: `code`, `name` | 200 + `PersonResponse` | 400 para `IllegalArgumentException`; 500 para o resto | `code` é obrigatório na entidade; nome ausente pode gerar NPE e 500 |
| GET | `/persons/{code}` | UUID no path | 200 + `PersonResponse` | 404 se o serviço devolver `null`; 500 para UUID inválido ou erro | Usa `PersonSpringDataRepository` |
| POST | `/accounts` | `AccountForm`: `code`, `alias`, `person_code` | 200 + `AccountResponse` | 400 para validação; 500 se a pessoa não existir | `person_code` é snake_case via `@JsonNaming` |
| GET | `/accounts` | — | 200 + lista de `AccountResponse` | 500 em erro | Lista vazia devolve `[]`; o branch 404 é inalcançável |
| GET | `/accounts/{code}` | UUID no path | 200 + `AccountResponse` | 404 se `null`; 500 para UUID inválido ou erro | — |
| POST | `/outbox` | `OutboxForm`: `topic`, `metadata` | 200 + `OutboxResponse` | 500 para qualquer erro | Não há 400 específico |
| GET | `/outbox/{id}` | `Long` no path | 200 + `OutboxResponse` | 500 quando não encontrado | O 404 é inalcançável: `EntityNotFoundException` cai no catch genérico |

### 7.2 Contratos JSON

- `AccountForm` e `OutboxForm` usam `@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)`.
- `PersonForm`, `RegisterForm` e `LoginForm` não usam a anotação; esperam camelCase.
- As respostas (`PersonResponse`, `AccountResponse`, `OutboxResponse`, `TokenResponse`) são camelCase.
- `TokenResponse` expõe `accessToken`, `tokenType` e `expiresIn`. O refresh token nunca aparece no corpo.
- `finance-api/src/main/resources/application.yml` tenta configurar `property-naming-strategy=SNAKE_CASE`, mas a linha não é uma propriedade YAML válida. O naming global não deve ser considerado ativo.
- `OutboxResponse` expõe `datCreation` (nome do campo) e preenche `integrationStatus` com `outbox.getMetadata()` por engano.

### 7.3 Segurança

`SecurityConfig` define a cadeia:

- `POST /auth/register`, `/auth/login`, `/auth/refresh` e `/auth/logout` são públicos.
- Qualquer outra rota exige `Authorization: Bearer <access token>`.
- Sessão é `STATELESS`; não há login por formulário.
- CSRF do Spring é desativado; refresh e logout usam `X-Requested-With: XMLHttpRequest` e cookie
  `SameSite=Strict`.
- CORS aceita origens de `security.cors.allowed-origins` (padrão `http://localhost:3000`) com
  credenciais.

O access token é JWT HS256 com `iss`, `aud`, `sub` (código da pessoa), `jti`, `typ=access`, emitido
para 15 minutos. O refresh token é opaco, persistido como hash SHA-256 e válido por 7 dias. Reuso de
token revogado revoga a família inteira.

Não há permissionamento por dono nem rate limiting. Ver `docs/AUTH.md`.

## 8. Serviços

| Serviço | Métodos | Comportamento |
| --- | --- | --- |
| `PersonService` | `create(Person)`, `find(String)` | Cria e busca via `PersonSpringDataRepository`. Não há mais `PersonRepository` nem `PostgresPersonRepository`. |
| `AccountService` | `create(Account, UUID)`, `find(String)`, `list()` | Busca a pessoa por código via `PersonSpringDataRepository`, monta `AccountEntity` e salva. `list()` converte o `Iterable` em `ArrayList`. |
| `AuthService` | `register`, `login`, `refresh`, `logout` | Normaliza login, valida senha, cria pessoa/credencial, emite e rotaciona refresh tokens. |
| `RefreshTokenManager` | `issue`, `findForUpdate`, `revoke`, `revokeFamily`, `cleanupExpiredTokens` | Gera token opaco, persiste hash, aplica lock pessimista e limpa tokens antigos. |
| `CreditCardService` | `create(CreditCard)` | Salva `CreditCardEntity`. Não há controller. |
| `TransactionService` | `create(Transaction)` | Salva `TransactionEntity`. Não há controller. |
| `OutboxService` | `create(Outbox)`, `create(TransactionEntity)`, `find(Long)` | Cria outbox; a sobrecarga de transação usa o tópico `br.com.doliver.finance.transactions` e `transaction.toString()` como metadata. `find` lança `EntityNotFoundException`. |

Não há serviço para `Statement`.

## 9. Build, execução e CI

### 9.1 Comandos

Windows (PowerShell; o prefixo `.\` é obrigatório):

```powershell
.\gradlew.bat test
.\gradlew.bat check
.\gradlew.bat :finance-api:bootRun
.\gradlew.bat :finance-core:test --tests "br.com.doliver.service.PersonServiceTest"
```

Linux/macOS/Git Bash:

```bash
./gradlew test
./gradlew check
./gradlew :finance-api:bootRun
./gradlew :finance-core:test --tests "br.com.doliver.service.PersonServiceTest"
```

### 9.2 Banco local

```bash
docker compose up -d postgres
```

Depois, aplicar manualmente:

1. `finance-core/src/main/resources/database-user-creation.sql` (cria usuário e database).
2. `finance-core/src/main/resources/migration/postgres/V1_create.sql` (cria schema e tabelas).
3. `finance-core/src/main/resources/migration/postgres/V2_auth.sql` (cria credenciais e refresh tokens).

A API também exige `FINANCE_JWT_SECRET` com pelo menos 32 bytes.

O `docker-compose.yml` também sobe Zookeeper, broker Kafka, Schema Registry e Control Center, mas a aplicação não usa Kafka.

### 9.3 CI

`.github/workflows/gradle.yml`:

- Push na branch `develop`; pull requests para qualquer branch.
- Ubuntu, JDK 26 Temurin.
- Executa `gradle build`.
- Usa `actions/checkout@v3`, `actions/setup-java@v3` e `gradle/gradle-build-action@v2.6.0` (ações antigas).

## 10. Testes

Estado atual verificado: **48 testes, 0 falhas**.

| Módulo | Classe | Testes |
| --- | --- | --- |
| core | `AccountServiceTest` | 6 |
| core | `AuthServiceTest` | 7 |
| core | `CreditCardServiceTest` | 3 |
| core | `OutboxServiceTest` | 2 |
| core | `PersonServiceTest` | 4 |
| core | `TransactionServiceTest` | 5 |
| api | `AccountControllerTest` | 6 |
| api | `AuthControllerTest` | 10 |
| api | `PersonControllerTest` | 5 |

Padrões:

- Testes unitários de serviço usam JUnit 6, Mockito e factories em `finance-core/src/test/java/br/com/doliver/factory`.
- Testes de API usam `IntegrationTestConfig` com `@SpringBootTest(webEnvironment = RANDOM_PORT)`, `@ActiveProfiles("test")` e REST Assured.
- `IntegrationTestConfig` registra e autentica um usuário antes de cada teste. Use `givenAuthenticated()` nas rotas protegidas e `givenWithRefreshCookie()` nos fluxos de refresh.
- O perfil `test` usa H2, `ddl-auto: create-drop` e console H2 habilitado.
- Não há Testcontainers nem teste contra PostgreSQL real.
- `AccountControllerTest.shouldListAccounts` busca pelo código da conta, sem depender de índice.
- `finance-core/src/test/resources/application-test.yml` está vazio; a configuração efetiva de teste da API fica em `finance-api/src/test/resources/application-test.yml`.

## 11. Kafka e outbox

O Docker Compose sobe a infraestrutura Kafka:

- `zookeeper`
- `broker`
- `schema-registry`
- `control-center`

A aplicação, porém, não tem dependência `spring-kafka`, não tem `KafkaTemplate`, não tem producer/consumer e não tem configuração ativa. O `KafkaConfig` existente está em `application/core`, um diretório fora do build, e está vazio. As propriedades Kafka em `finance-core/src/main/resources/application.yml` estão comentadas.

O `Outbox` é apenas persistência:

- `OutboxEntity` grava `topic`, `metadata`, `integrationStatus` (default `"W"`) e timestamps.
- `OutboxService.create(TransactionEntity)` monta um evento com tópico fixo e `toString()` da transação.
- Não há scheduler, publisher, retry, dead-letter ou atualização de status.
- Não há endpoint para processar outbox pendente.

## 12. Dívidas técnicas e riscos

| Severidade | Problema | Evidência | Impacto | Direção |
| --- | --- | --- | --- | --- |
| Alta | Sem Flyway/Liquibase; `V1_create.sql` destrutivo | `migration/postgres/V1_create.sql` começa com `drop table` | Schema drift e perda de dados em execução manual | Adotar migração versionada; separar script de reset |
| Alta | Registro aberto | `POST /auth/register` é público | Qualquer pessoa cria conta e acessa a API | Exigir convite, aprovação ou verificação de e-mail |
| Alta | Sem permissionamento por dono | rotas protegidas só verificam autenticação | Usuário lê e altera recursos de outros | Adicionar vínculo `person` e checagem por recurso |
| Alta | Sem rate limiting | `AuthController` não limita tentativas | Força bruta de senha e abuso de refresh | Limitar login, registro e refresh por IP/login |
| Média | Access token não revogável | JWT stateless de 15 min | Token roubado vale até expirar | Reduzir TTL ou adicionar denylist |
| Média | Sem rotação de chave JWT | um único `security.jwt.secret` | Vazamento exige troca coordenada | Suportar múltiplos `kid` e rotação |
| Média | `GET /outbox/{id}` nunca devolve 404 | `OutboxService.find` lança `EntityNotFoundException`; controller captura `Exception` | Cliente recebe 500 para recurso inexistente | Mapear `EntityNotFoundException` para 404 |
| Média | `OutboxResponse.integrationStatus` recebe `metadata` | `OutboxResponse` linha 24 | Resposta incorreta | Usar `outbox.getIntegrationStatus()` |
| Média | Testes só com H2; sem PostgreSQL real | `application-test.yml` | Divergências de dialeto passam despercebidas | Adicionar Testcontainers |
| Baixa | `property-naming-strategy=SNAKE_CASE` inválido no YAML | `finance-api/src/main/resources/application.yml` linha 7 | Naming global não aplicado | Usar `property-naming-strategy: SNAKE_CASE` ou remover |
| Baixa | `StatementEntity` faz cast direto de domínio para entidade | `StatementEntity` construtor | `ClassCastException` se outro adapter for usado | Receber entidades ou usar mapper explícito |
| Baixa | `CreditCardEntity` não valida `code` | construtor | Erro de banco em vez de 400 | Validar como Account/Person |
| Baixa | `OutboxController.create` não distingue validação de erro interno | controller | 500 para entrada inválida | Mapear `IllegalArgumentException` para 400 |
| Baixa | `application/` órfão e `build.gradle.bkp` legado | estrutura do repo | Confusão para agentes e humanos | Remover ou documentar como histórico |
| Baixa | Imagens `latest` e bind mounts no Compose | `docker-compose.yml` | Builds não reproduzíveis | Fixar versões e usar named volumes |
| Baixa | CI usa actions antigas | `.github/workflows/gradle.yml` | Manutenção e segurança | Atualizar actions |

## 13. Mapa de navegação para agentes

| Pergunta | Leia primeiro |
| --- | --- |
| Como o projeto é montado? | `settings.gradle.kts`, `finance-core/build.gradle.kts`, `finance-api/build.gradle.kts` |
| Como a API sobe? | `ApiApplication.java`, `finance-api/src/main/resources/application.yml`, README |
| Como um endpoint funciona? | `controller/`, `dto/form/`, `dto/response/`, `service/` |
| Como o banco é criado? | `application.yml`, `database-user-creation.sql`, `migration/postgres/V1_create.sql`, `V2_auth.sql` |
| Como o domínio se relaciona? | `domain/`, `database/entity/`, `docs/finance.xml` |
| Como a autenticação funciona? | `docs/AUTH.md`, `SecurityConfig`, `AuthController`, `AuthService`, `JwtService` |
| Como testar? | `finance-core/src/test`, `finance-api/src/test`, `application-test.yml` |
| O que é outbox? | `OutboxEntity`, `OutboxService`, `OutboxController`, `docker-compose.yml` |
| Quais são os riscos? | seção 12 deste documento |
| Quais regras seguir? | `AGENTS.md` |

## 14. Glossário

- **Pessoa**: dono de contas e cartões.
- **Conta**: conta financeira de uma pessoa, identificada por UUID.
- **Cartão**: cartão de crédito de uma pessoa, com bandeira.
- **Transação**: lançamento financeiro com valor, categoria e descrição.
- **Extrato**: associação entre transação e conta ou cartão, com saldo e data de referência.
- **Outbox**: tabela de eventos pendentes de integração; hoje sem publicação.
- **Credencial**: login e hash de senha vinculados a uma pessoa.
- **Access token**: JWT de curta duração enviado no cabeçalho `Authorization`.
- **Refresh token**: token opaco de longa duração guardado em cookie `HttpOnly`; renova o access token.
- **Família de refresh token**: conjunto de tokens ligados pela mesma sessão; reuso revoga a família.
- **Form**: DTO de entrada que se adapta a uma interface de domínio.
- **Response**: DTO de saída construído a partir do domínio.
- **Steering**: instrução persistente que orienta o comportamento de agentes; neste repo, `AGENTS.md` e este documento.
- **Skill**: instrução carregada sob demanda por um agente; ver `.opencode/skills`.
- **Agent**: perfil de assistente com prompt, permissões e modo; ver `.opencode/agents`.
