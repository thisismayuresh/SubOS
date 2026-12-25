# AGENTS.md

Guidelines for agents working in this repository.

## Project

- Java 25 + Spring Boot 3.5 backend in `com.subos`, built with Maven (`pom.xml`).
- PostgreSQL + Flyway (`src/main/resources/db/migration`); Redis for distributed locks and WebSocket fan-out.
- The NestJS reference lives outside this repo and must not be modified.

## Commands

```bash
# Compile
mvn -q -DskipTests compile

# Run all tests
mvn -q test

# Full verification
mvn -q clean verify

# Run locally (requires PostgreSQL/Redis from docker-compose.yml)
mvn spring-boot:run
```

Docker is optional for unit tests; integration/runtime verification requires PostgreSQL and Redis.

## Code conventions

- Follow package-by-feature with layer subpackages: `<domain>/{controller,dto,enums,repository,service,job}`. All JPA `@Entity` classes live in the shared top-level `entity/` package. Do not mix DTOs, entities, controllers, and repositories in the same folder. Shared infrastructure belongs in `common/<concern>` or `config`.
- `/api/v1` is configured via `server.servlet.context-path` in `application.yml`; controllers map relative paths (for example `@RequestMapping("/customers")`) and build `Location` headers from the current context path.
- Follow existing layer flow: `Controller -> Service -> Repository/Entity`, with DTO records (`<Domain>Dtos.java` in `dto`). Use constructor injection, no field injection, no Lombok, and keep methods small and readable.
- Do not add comments unless they explain non-obvious constraints; prefer self-documenting code.
- Use `BigDecimal` with `MoneyUtils` for money/units. Never use floating point for currency, odds, stakes, or balances.
- All API errors must flow through `ApiException` subclasses and `GlobalExceptionHandler`, returning `ApiError` (timestamp millis, status, error, code, message, path, fieldErrors).
- Controllers return DTOs, never JPA entities. Validate request bodies with `jakarta.validation`; protect project scope with `@AuthenticationPrincipal ApiPrincipal`.
- Every mutating operation that moves wallet units or creates financial records must be transactional, lock the relevant rows, and use an idempotency key.
- Persist monetary/betting values with explicit precision/scale; keep timestamps as `Instant` in UTC.
- New/changed entities require a matching Flyway migration (never rely on `ddl-auto` updates; it is `validate`).
- Use `AppProperties` for infrastructure config; runtime limits/rewards/bootstrap settings live in the `app_settings` table and are loaded through `AppSettingsService` (seeded by `demo_seed.sql`).
- Reuse existing infrastructure: `RedisLockService` for distributed jobs, `RealtimePublisher` for STOMP/Redis fan-out, `OffsetPageRequest`/`PageResponse` for pagination, `WalletService` for all balance changes.
- Never expose secrets or log API keys/tokens.
- Add focused JUnit 5 tests for new domain logic; run `mvn -q test` before finishing.
