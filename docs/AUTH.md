# Autenticação e autorização

> Estado verificado no código em 2026-12-05. Regras operacionais ficam em `AGENTS.md`.

## 1. Visão geral

A API usa dois tokens:

| Token | Formato | Duração | Onde fica | Uso |
| --- | --- | --- | --- | --- |
| Access token | JWT HS256 | 15 minutos | Cabeçalho `Authorization: Bearer <token>` | Autentica chamadas à API |
| Refresh token | 32 bytes aleatórios, Base64 URL-safe | 7 dias (TTL absoluto) | Cookie `HttpOnly` | Renova o access token |

O refresh token é opaco. O banco guarda apenas o hash SHA-256. O valor bruto só existe no cookie do
cliente e nunca é devolvido no corpo da resposta.

## 2. Endpoints

| Método | Caminho | Público | Entrada | Sucesso |
| --- | --- | --- | --- | --- |
| POST | `/auth/register` | Sim | `RegisterForm` (`name`, `login`, `password`) | 201 + `PersonResponse` |
| POST | `/auth/login` | Sim | `LoginForm` (`login`, `password`) | 200 + `TokenResponse`, `Set-Cookie` |
| POST | `/auth/refresh` | Sim, com cookie e header CSRF | Cookie de refresh | 200 + `TokenResponse`, `Set-Cookie` |
| POST | `/auth/logout` | Sim, com cookie e header CSRF | Cookie de refresh | 204, cookie limpo |

Todas as outras rotas exigem `Authorization: Bearer <access token>`. Sem token válido, a resposta é
`401 Unauthorized` com corpo `{"error":"unauthorized"}`.

### 2.1 Contratos

`RegisterForm` e `LoginForm` usam camelCase. `TokenResponse` devolve:

```json
{
  "accessToken": "...",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

## 3. Fluxos

### 3.1 Registro

1. Normaliza `login` para minúsculas e remove espaços.
2. Valida nome, login e senha (12 a 72 bytes).
3. Rejeita login duplicado com `409 Conflict`.
4. Cria `Person` e `Credential` na mesma transação.
5. Devolve `201` com `PersonResponse`.

O registro não autentica automaticamente. O cliente precisa chamar `/auth/login`.

### 3.2 Login

1. Busca a credencial pelo login normalizado.
2. Compara a senha com BCrypt.
3. Se a credencial não existir, compara com um hash fictício para reduzir diferença de tempo.
4. Cria uma família de refresh token e persiste o hash.
5. Devolve access token no corpo e refresh token no cookie.

### 3.3 Refresh e rotação

1. Lê o refresh token do cookie.
2. Exige `X-Requested-With: XMLHttpRequest`.
3. Busca o hash com lock pessimista.
4. Se o token estiver revogado, revoga a família inteira e devolve `401`.
5. Se estiver expirado, devolve `401`.
6. Revoga o token atual e emite um novo token da mesma família.

Reuso de token revogado é tratado como possível roubo. A família inteira é revogada.

### 3.4 Logout

1. Lê o refresh token do cookie.
2. Exige `X-Requested-With: XMLHttpRequest`.
3. Revoga o token atual.
4. Limpa o cookie.

O endpoint é público para funcionar mesmo com access token expirado.

## 4. Cookie de refresh

Configuração de produção:

| Atributo | Valor |
| --- | --- |
| Nome | `__Secure-finance_refresh` |
| `HttpOnly` | `true` |
| `Secure` | `true` |
| `SameSite` | `Strict` |
| `Path` | `/auth` |
| `Max-Age` | TTL do refresh token |

Em teste, o nome é `finance_refresh_test` e `Secure=false`. O prefixo `__Secure-` exige
`Secure=true`; não use esse prefixo com `Secure=false`.

## 5. Configuração

`finance-api/src/main/resources/application.yml`:

```yaml
security:
  jwt:
    secret: ${FINANCE_JWT_SECRET}
    issuer: finance-api
    access-ttl: PT15M
    refresh-ttl: PT168H
  refresh-cookie:
    name: ${FINANCE_REFRESH_COOKIE:__Secure-finance_refresh}
    secure: ${FINANCE_REFRESH_COOKIE_SECURE:true}
    same-site: Strict
    path: /auth
  cors:
    allowed-origins: ${FINANCE_ALLOWED_ORIGINS:http://localhost:3000}
```

`FINANCE_JWT_SECRET` é obrigatório e precisa ter pelo menos 32 bytes. A aplicação não sobe sem ele.
O mesmo segredo assina e valida os tokens. Não há suporte a rotação de chave nem a múltiplos `kid`.

## 6. Persistência

Tabelas criadas por `migration/postgres/V2_auth.sql` e `migration/oracle/V2_auth.sql`:

- `credential`: login único, hash BCrypt, vínculo 1:1 com `person`, indicador de ativação.
- `refresh_token`: hash único, família, vínculo com `credential`, expiração e revogação.

O refresh token não tem relação JPA; as entidades usam `Long` para os IDs das FKs.

A limpeza agendada remove tokens expirados há mais de 30 dias. Roda às 03:00.

## 7. Testes

- `finance-core/.../service/AuthServiceTest`: registro, login, rotação, reuso e logout.
- `finance-api/.../controller/AuthControllerTest`: contratos HTTP, cookie, CSRF, rotação, reuso e
  logout.
- `IntegrationTestConfig` registra e autentica um usuário antes de cada teste. Use
  `givenAuthenticated()` para rotas protegidas e `givenWithRefreshCookie()` para refresh/logout.

## 8. Pendências e riscos

| Severidade | Risco | Impacto | Direção |
| --- | --- | --- | --- |
| Alta | Registro aberto | Qualquer pessoa cria conta e acessa a API | Exigir convite, aprovação ou verificação de e-mail |
| Alta | Sem permissionamento por dono | Usuário autenticado lê e altera recursos de outros | Adicionar vínculo `person` e checagem por recurso |
| Alta | Sem rate limiting | Força bruta de senha e abuso de refresh | Limitar login, registro e refresh por IP/login |
| Média | Access token não revogável | Token roubado vale por até 15 minutos | Reduzir TTL ou adicionar denylist |
| Média | Sem rotação de chave JWT | Vazamento do segredo exige troca coordenada | Suportar múltiplos `kid` e rotação |
| Média | Sem verificação de e-mail | Login não prova posse do endereço | Adicionar fluxo de verificação |
| Média | Sem bloqueio por tentativas | Senha fraca pode ser atacada online | Adicionar lockout e auditoria de falhas |
| Média | Sem Testcontainers | Divergência entre H2 e PostgreSQL passa | Adicionar teste real de persistência |
| Baixa | Sem denylist de refresh token por dispositivo | Não há lista de sessões ativas | Adicionar gerenciamento de sessões |
| Baixa | Sem auditoria de eventos de auth | Difícil investigar incidentes | Registrar login, falha, refresh e reuso |

Itens já mitigados:

- Refresh token só em cookie `HttpOnly` e `SameSite=Strict`.
- Hash SHA-256 do refresh token no banco.
- Rotação estrita e revogação de família em reuso.
- CSRF por header obrigatório em refresh e logout.
- BCrypt com custo 12.
- Comparação de senha com hash fictício para reduzir enumeração por tempo.
- Mensagens genéricas para credencial inválida.
