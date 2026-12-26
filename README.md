# SubOS (Java)

Production-grade usage-based membership, wallet, referral, and billing backend rewritten from the NestJS reference as a modular Spring Boot 3 / Java 25 service.

## Technology stack

| Concern | Technology | Usage |
| --- | --- | --- |
| Language / runtime | Java 25 with virtual threads | `spring.threads.virtual.enabled: true` |
| Application framework | Spring Boot 3.5.16 | Web, Validation, Security, AOP, Actuator |
| Persistence | Spring Data JPA / Hibernate 6 | Explicit entity mappings, `ddl-auto: validate` |
| Database | PostgreSQL 17 | Source of truth, JSONB columns, row locks, advisory locks |
| Schema migrations | Flyway | `src/main/resources/db/migration/V1__init_schema.sql` |
| Cache | Caffeine | Local auth-token cache and rate-limit fallback storage |
| Distributed coordination | Redis 7 (Lettuce) + PostgreSQL advisory locks | Distributed job locks, rate limiting, cross-instance pub/sub |
| Real-time | Spring WebSocket STOMP + Redis pub/sub | STOMP client endpoint `/ws` with cross-instance fan-out support |
| API docs | springdoc-openapi 2.8.17 | Swagger UI and OpenAPI JSON |
| Observability | Actuator + Micrometer Prometheus | Health probes and `/actuator/prometheus` |
| Testing | JUnit 5, Mockito, Spring Boot Test | Unit tests for pure domain logic and Redis fallbacks |

Stripe and Razorpay are intentionally omitted. All balance movement is handled by the internal wallet described below.

## Quick start

Prerequisites: JDK 25, Maven 3.9+, Docker with Compose.

```bash
cp .env.example .env
docker compose up -d
mvn spring-boot:run
```

The service starts on `http://localhost:8080`. On first startup `DataInitializer` creates the `default` project and API key `subos-local-api-key` using the `app_settings` database table (seeded by `demo_seed.sql`, with safe defaults if the table is empty).

Build, test, and package:

```bash
mvn clean verify
```

Run the packaged JAR:

```bash
mvn -DskipTests package
java -jar target/subos-1.0.0.jar
```

Container build:

```bash
docker build -t subos .
```

## Running and using Swagger UI

1. Start PostgreSQL, Redis, and the application using the quick-start commands above.
2. Open Swagger UI in a browser: `http://localhost:8080/swagger-ui.html`.
3. OpenAPI JSON is available at `http://localhost:8080/v3/api-docs`.
4. Click **Authorize** in Swagger UI, enter either the API key (default `subos-local-api-key`) for the `X-API-Key` security scheme or a JWT access token for the `BearerAuth` security scheme, and authorize.
5. Expand any endpoint, click **Try it out**, fill parameters/body, and execute.
6. The optional `X-Project-Id` header may be supplied with API-key auth; if present it must match the API key's project. The bootstrap API key belongs to the `default` project.

Equivalent curl request:

```bash
curl -X GET 'http://localhost:8080/api/v1/projects' \
  -H 'X-API-Key: subos-local-api-key'
```

User signup and login return a JWT access token (signup also creates a project and returns its API key):

```bash
curl -X POST 'http://localhost:8080/api/v1/auth/signup' \
  -H 'Content-Type: application/json' \
  -d '{"email":"owner@example.com","password":"StrongPass123!","fullName":"Owner"}'

curl -X POST 'http://localhost:8080/api/v1/auth/login' \
  -H 'Content-Type: application/json' \
  -d '{"email":"owner@example.com","password":"StrongPass123!"}'

curl -X GET 'http://localhost:8080/api/v1/projects' \
  -H 'Authorization: Bearer <accessToken>'
```

### Postman collection

Import the ready-to-use collection and local environment from `postman/`:

- `postman/SubOS.postman_collection.json` — all REST endpoints grouped by domain with request bodies, query params, auth headers, example flows, and scripts that capture created IDs into collection variables.
- `postman/SubOS.local.postman_environment.json` — local variables (`baseUrl`, `apiKey`, IDs, sample user/codes).

Suggested order: List Projects -> Create Billable Metric -> Create Plan -> Create User -> Credit Wallet -> Purchase Plan -> Usage/Webhooks. Swagger UI remains available at `http://localhost:8080/swagger-ui.html` with either API-key authorization via `X-API-Key` or JWT authorization via `Authorization: Bearer <token>`.

All REST endpoints are under `/api/v1`, configured via `server.servlet.context-path` (`API_CONTEXT_PATH` env var). Pagination uses `offset` and `limit` query parameters and returns `{ "items": [...], "meta": { "total", "limit", "offset" } }`.

## Configuration

Key environment variables (see `.env.example`):

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8080` | HTTP port |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | `localhost`, `5432`, `subos`, `subos`, `subos` | PostgreSQL connection |
| `SUBOS_JWT_SECRET`, `SUBOS_JWT_EXPIRATION` | local dev secret, `PT24H` | HMAC-SHA256 JWT signing secret (minimum 32 bytes) and access-token lifetime |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6379` | Redis connection |

Typed infrastructure configuration is bound in `config/AppProperties.java`; defaults are in `src/main/resources/application.yml`. Business/runtime settings are stored in the `app_settings` database table and loaded by `settings/service/AppSettingsService.java`:

- `bootstrap.*` — first-run project name, currency, and API key
- `referral.*` — referee/referrer reward units and maximum referrals per user

The table is seeded and refreshed by `src/main/resources/db/seed/demo_seed.sql`; if a row is missing, `AppSettingsService` falls back to the defaults documented in that seed. Redis connect/command timeouts are both 2 seconds.

## Application architecture

### Package layout

The code follows package-by-feature with layer subpackages inside each domain, plus one shared `entity/` package for all JPA entities. DTOs, controllers, repositories, services, enums, and scheduled jobs are never mixed in the same folder:

```text
com.subos
├── config/                      # Application properties, security/realtime/Redis/webhook configuration, bootstrap initializer
├── settings/                    # Database-backed app settings repository/service
├── entity/                      # Shared JPA entities (all @Entity classes across domains)
├── common/
│   ├── api/                     # Pagination and API response/error models
│   ├── exception/               # ApiException hierarchy and GlobalExceptionHandler
│   ├── locking/                 # DistributedLockService (Redis + PostgreSQL fallback)
│   ├── persistence/             # AuditableEntity base class
│   ├── ratelimit/               # @RateLimit aspect and resilient fixed-window limiter
│   ├── realtime/                # RealtimeMessage, RealtimePublisher
│   ├── security/                # API-key/JWT filters, @AuthenticatedApi interceptor, JWT service, security configuration
│   └── util/                    # MoneyUtils
├── auth/                        # controller/ dto/ repository/ service/
├── billablemetric/              # controller/ dto/ enums/ repository/ service/
│   └── service/charge/          # Charge strategy implementations and registry
├── checkout/                    # controller/ dto/ service/
├── coupon/                      # controller/ dto/ enums/ repository/ service/
├── user/                    # controller/ dto/ repository/ service/
├── invoice/                     # controller/ dto/ enums/ repository/ service/
├── membership/                  # controller/ dto/ enums/ job/ repository/ service/
├── plans/                       # controller/ dto/ enums/ repository/ service/
├── project/                     # controller/ dto/ repository/ service/
├── referral/                    # controller/ dto/ enums/ repository/ service/
├── tax/                         # controller/ dto/ repository/ service/
├── transaction/                 # controller/ dto/ enums/ repository/ service/
├── usage/                       # controller/ dto/ enums/ repository/ service/
├── wallet/                      # controller/ dto/ enums/ repository/ service/
└── webhook/                     # controller/ dto/ enums/ job/ repository/ service/
```

### Request flow

```mermaid
flowchart LR
    Client -->|X-API-Key| Filter[ApiKeyAuthenticationFilter]
    Filter --> Security[Spring Security]
    Security --> Controller
    Controller --> Service
    Service --> Repos[JPA Repositories / PostgreSQL]
    Service --> Wallet[WalletService / Ledger]
    Service --> Webhook[WebhookService queue]
    Service --> Publisher[RealtimePublisher]
    Publisher --> Redis[(Redis pub/sub)]
    Redis --> Listener[RealtimeMessageListener]
    Listener --> WS[STOMP /topic]
    Publisher -. Redis unavailable .-> WS
    Scheduler[Scheduled Jobs] --> Lock[DistributedLockService]
    Lock --> Redis
    Lock -. Redis unavailable .-> DBLock[PostgreSQL advisory lock]
    RateLimiter[RedisFixedWindowRateLimiter] --> Redis
    RateLimiter -. Redis unavailable .-> Local[Caffeine local fallback]
```

### Domain modules

| Module | Responsibility |
| --- | --- |
| `project`, `auth` | Projects, user signup/login with BCrypt passwords and JWT access tokens, generated/updated API tokens, project scoping |
| `billablemetric` | Metrics with `FIXED`, `BINARY`, and `VOLUME_BASED` charge calculators behind `ChargeCalculator` strategy interface and registry |
| `plans` | Plans, charges, intervals, payment modes, default plan handling |
| `checkout`, `coupon`, `tax` | Quote calculation, coupon validation/redemption, tax resolution, idempotent plan purchases |
| `membership` | Membership activation/renewal/cancellation/expiry, usage/meta snapshots, quota computation, bulk cancellation, lifecycle job |
| `user`, `referral` | User lifecycle, unique referral codes, referral validation/rewards, maximum referral limits |
| `wallet` | Per-project/user units wallet (`available_units`, `held_units`), idempotent ledger mutations |
| `usage` | Usage events (consume/add credits/reset), quota checks, FIXED quota + grace enforcement, volume charge recalculation, threshold webhook queueing |
| `transaction`, `invoice` | Transaction history and invoice generation/retrieval |
| `webhook` | Endpoint management, event queue, asynchronous delivery, retry/redelivery, delivery status tracking |

### Wallet replaces Stripe/Razorpay

- Balances are whole units (`available_units`, `held_units`) mapped 1:1 to the plan currency.
- Every mutation writes an idempotent ledger entry with a transaction and invoice record where applicable.
- Checkout debits available units atomically under a row lock.
- All wallet writes are transactional and use unique idempotency keys.

### Concurrency, idempotency, and locking

- Pessimistic row locks (`find...ForUpdate`) protect users, wallets, and memberships from concurrent mutation.
- Referral rewards, wallet mutations, coupon redemptions, and transactions use stable idempotency keys or unique constraints.
- Scheduled jobs use `DistributedLockService.runWithLock(...)`: Redis `SET NX` with TTL normally, PostgreSQL `pg_try_advisory_xact_lock` fallback if Redis is unavailable.

### Failure handling and Redis degradation

PostgreSQL is the source of truth; Redis is an optimization/coordination layer. Failure modes are handled as follows:

| Redis dependency | Behavior when Redis is down | Impact / recovery |
| --- | --- | --- |
| Auth token cache | Cache is Caffeine (in-process); auth falls back to PostgreSQL lookup | No Redis dependency for authentication |
| Rate limiter (`RedisFixedWindowRateLimiter`) | Catches `DataAccessException` and uses a Caffeine-backed local fixed-window limiter on each instance | API stays available; effective cluster limit becomes approximately `limit × instances` until Redis recovers |
| Distributed job locks (`DistributedLockService`) | Catches Redis failure, logs a warning, and acquires a PostgreSQL transaction advisory lock on a dedicated connection while running work | Jobs continue safely with cluster-wide mutual exclusion through PostgreSQL; if PostgreSQL is also unavailable, work is skipped rather than risking duplicate execution |
| Realtime publishing (`RealtimePublisher`) | Catches Redis publish failure and broadcasts directly through local `SimpMessagingTemplate` | Clients connected to the same instance still get updates; cross-instance fan-out resumes after Redis recovers, and REST remains authoritative |
| Redis pub/sub listener | Configured with a 5-second recovery interval and non-fatal error handler; subscribes again automatically | Cross-instance realtime resumes when Redis returns |
| Redis command/connect timeouts | 2s connect and command timeouts | Bounds request/thread blocking during outages |

Logging is emitted without full stack traces for expected Redis outages to avoid log flooding; database and unexpected failures retain full error context.

### Real-time updates

- WebSocket endpoint: `/ws` (STOMP), simple broker `/topic`, application prefix `/app`.
- `CONNECT` requires a valid `X-API-Key`; authenticated principals carry project scope.
- `RealtimePublisher` fans out STOMP payloads through Redis channel `subos-realtime` (configurable via `subos.realtime.redis-channel`), with local `SimpMessagingTemplate` fallback when Redis is unavailable.

### Security

- API-key authentication via `X-API-Key` header; bootstrap key only used to create the initial token.
- Email/password signup and login issue HMAC-SHA256 JWT access tokens (`Authorization: Bearer <token>`); passwords are stored as BCrypt hashes and never returned.
- Public paths are limited to `POST /api/v1/auth/signup`, `POST /api/v1/auth/login`, health/info/prometheus, OpenAPI/Swagger, and WebSocket handshake; all business controllers and the auth-token update endpoint are annotated with `@AuthenticatedApi` and require either a valid API key or JWT.
- `@AuthenticatedApi` is enforced by `AuthenticatedApiInterceptor`, which rejects unauthenticated/anonymous requests with `401 UNAUTHENTICATED`.
- Optional `X-Project-Id` header must match the API key's project.
- Project updates are restricted to the token's own project.
- Logs never include API keys/tokens/passwords.

### Startup bootstrap

`DataInitializer` runs on startup and creates the default project and default token only when missing. It skips creating a duplicate token if the configured bootstrap API key already belongs to another project.

## API overview

All endpoints except `POST /api/v1/auth/signup` and `POST /api/v1/auth/login` require `X-API-Key` or `Authorization: Bearer <JWT>`.

| Area | Endpoints |
| --- | --- |
| Projects/Auth | `POST /api/v1/auth/signup`, `POST /api/v1/auth/login`, `PUT /api/v1/auth`, `GET/POST /api/v1/projects`, `GET/PUT /api/v1/projects/{idOrName}` |
| Users | `POST/GET /api/v1/users`, `GET/PUT/DELETE /api/v1/users/{externalId}` |
| Wallet | `GET /api/v1/users/{externalId}/wallet`, `POST .../credit`, `POST .../debit` (requires `Idempotency-Key`), `GET .../transactions` |
| Referrals | `POST /api/v1/referrals/apply`, `GET /api/v1/users/{externalId}/referrals` |
| Metrics | `POST/GET /api/v1/billable-metrics`, `GET/PUT/DELETE /api/v1/billable-metrics/{metricId}` |
| Plans | `POST/GET /api/v1/plans`, `GET/PUT/DELETE /api/v1/plans/{planIdOrCode}` |
| Checkout/Purchase | `POST /api/v1/plans/{planIdOrCode}/buy/{externalUserId}`, `GET /api/v1/checkout/quote`, `GET /api/v1/checkout/info/{planCode}/{externalUserId}` |
| Subscriptions | `GET /api/v1/subscriptions/{externalId}`, `GET .../metrics`, `DELETE .../{externalId}`, `POST /api/v1/subscriptions/bulk-cancellation` |
| Coupons | CRUD under `/api/v1/coupons`, `PUT .../{code}/status`, `GET .../{code}/apply/{externalId}/plan/{planCode}` |
| Usage | `POST /api/v1/events` (consume), `POST /api/v1/events/add` (restore credits), `POST /api/v1/events/reset`, `GET /api/v1/usage/check` |
| Taxes | `POST/GET /api/v1/taxes`, `PUT/DELETE /api/v1/taxes/{taxRateId}` |
| Transactions/Invoices | `GET /api/v1/transactions/{externalId}/history`, `GET /api/v1/transactions/by-id/{transactionId}`, `GET /api/v1/invoices/{invoiceId}`, `GET /api/v1/invoices/by-transaction/{transactionId}`, `GET /api/v1/invoices/users/{externalId}` |
| Webhooks | CRUD under `/api/v1/webhooks`, `GET /api/v1/webhooks/deliveries`, `POST /api/v1/webhooks/deliveries/{deliveryId}/redeliver` |

### Charge model properties

- Billable metric codes are normalized to uppercase and enforced uppercase (`code = upper(code)`) per project. Each metric has a `type` of `FIXED`, `BINARY`, or `VOLUME_BASED`.
- `FIXED`: `{"units": 100}` or a numeric value; usage is checked against quota plus grace and remaining units are returned. Available units are `membership.meta[metricCode] - membership.usage[metricCode]`. Use `{"units": "unlimited"}` (or `"unlimited"`) for an unlimited quota: consumption never hits a quota ceiling, `availableUnits` is returned as `"unlimited"`, and metrics expose `allocated`, `available`, and `remaining` as `"unlimited"` while `used` remains numeric.
- Usage events support `CONSUME` (adds to used units), `ADD` (restores consumed credits without exceeding current used units), and `RESET` (sets used units directly). `VOLUME_BASED` recalculates the membership charge after every event. Each consume/add/reset response returns `units`, `unitsUsed`, `consumedUnits`, computed `availableUnits` (a number, or `"unlimited"` for unlimited `FIXED` metrics), and `charge` (the cumulative metric charge at 6-decimal precision; zero for `FIXED`/`BINARY`); `availableUnits` is derived from membership allocation and usage, not stored on `usage_events`. `GET /api/v1/usage/check` also returns the current `charge`.
- Reset behavior: `RESET` stores the new used-unit total (not a delta), so resetting to `0` restores the full allocation. On activation/renewal, metrics with `resetOnRenewal=true` start at `0` used units; metrics with `resetOnRenewal=false` retain the previous used units.
- `BINARY`: `{"available": true}`; no numeric quota, usage events are rejected.
- Membership metrics are seeded from plan charges into `memberships.meta`. A metric absent from `memberships.meta` is treated as not purchased.
- New users are automatically enrolled in the default plan when it is free (`fixedCost == 0`). The seeded default `free-starter` plan grants 25 `CREDITS` and `BASIC_FEATURES=true` (`BINARY`), with no `VOLUME_BASED` charges. Paid plans can sell `VOLUME_BASED` metrics with custom `lastUnit` tiers and an optional unbounded final tier.
- Individual add-ons: create a plan with `planKind: "ADDON"` and charges for the metrics being sold, then purchase it through `POST /api/v1/plans/{planIdOrCode}/buy/{externalUserId}`. The purchase merges charges into the active membership metadata without resetting existing usage: `FIXED` charges add units to the allocation, an unlimited `FIXED` charge sets the metric to `"unlimited"`, `BINARY` charges set availability to `true`, and `VOLUME_BASED` charges are rejected. The demo seed includes a `credits-50` add-on plan granting 50 `CREDITS`.
- `VOLUME_BASED`: graduated contiguous tiers, e.g.
  `[{"firstUnit":1,"lastUnit":10,"perUnit":2},{"firstUnit":11,"lastUnit":null,"perUnit":1.5}]`
  (`first_unit`, `last_unit`, `per_unit` aliases accepted; `"∞"`/`null` means unbounded). A tier may use `perUnit: 0` for free units. Tiers are non-retroactive: once usage passes a free tier, only units in the next tier are charged at its `perUnit` rate. Membership usage charges are stored at `numeric(19, 6)` precision.

## Database and migrations

- Flyway migrations live in `src/main/resources/db/migration` (`V1__init_schema.sql`, `V2__drop_usage_event_available_units.sql`, `V3__uppercase_metric_codes_and_drop_units_used.sql`, `V4__add_billable_metric_type.sql`, `V5__drop_membership_ticket_entries.sql`, `V6__remove_betting_schema_and_plan_entries.sql`, `V7__increase_membership_charge_precision.sql`).
- Hibernate runs with `ddl-auto: validate`; add new Flyway migrations and keep entity mappings in sync.
- JSONB columns use Hibernate `@JdbcTypeCode(SqlTypes.JSON)`; timestamps are `Instant` in UTC.
- Coupons use soft delete with a partial unique index `uk_coupons_project_code_active` on `(project_id, code) WHERE deleted_at IS NULL`.
- Demo seed data: `src/main/resources/db/seed/demo_seed.sql` (22 demo users, free default plus paid/add-on plans, wallets, ledger entries, transactions, invoices, usage events, referrals, and webhooks). Users 8-12 (`DUMMYJSON-USER-0008` through `DUMMYJSON-USER-0012`) are seeded on the default `free-starter` plan; the free plan has no `VOLUME_BASED` charges. Membership `00000000-0000-4000-8900-000000000001` is seeded with `API_CALLS` tiers 1-10 free, 11-100 at 0.001, 101-1000 at 0.002, and 1001+ at 0.003. Run it after Flyway has created the schema:
  `psql -h localhost -U subos -d subos -v ON_ERROR_STOP=1 -f src/main/resources/db/seed/demo_seed.sql`.
  It creates the `subos-demo` project with API key `subos-demo-seed-api-key`, upserts the `app_settings` runtime configuration rows, and can be re-run safely (it only replaces that demo project and refreshes app settings).
- Seeded login accounts: one `user_accounts` row per demo user, all with BCrypt-hashed password `Test@123` (for example `emily.johnson@x.dummyjson.com`, `michael.williams@x.dummyjson.com`, `sophia.brown@x.dummyjson.com`, and the remaining seeded user emails). The full list is in the header of `demo_seed.sql`.

## Testing and operations

- Unit tests: `mvn test` (JUnit 5 + Mockito).
- Current tests cover the three charge calculators, usage use cases, membership add-ons and metrics, settings, authentication/security, Redis rate-limiter fallback, realtime local fallback, and PostgreSQL advisory-lock fallback for background jobs.
- Runtime database integration validation against PostgreSQL requires Docker; integration tests should use Testcontainers/PostgreSQL when Docker is available.
- Actuator endpoints: `/actuator/health` (liveness/readiness probes enabled), `/actuator/info`, `/actuator/prometheus`.
- Logs go to stdout via `logback-spring.xml`; SQL logging is kept at WARN by default.
