# Copilot Instructions — Smart Task Manager

## Default Agent

When asked to implement a feature or make a non-trivial change, always use the **orchestrator** agent
by default. The orchestrator coordinates the full design → implement → test pipeline via the architect,
developer, and tester agents in sequence. Only bypass the orchestrator when the user explicitly requests
a specific agent (e.g. "use the developer agent") or the task is clearly trivial (e.g. a single-line
rename or config tweak).

## Project Overview

**Smart Task Manager** is a production-ready Kotlin backend REST API with AI-driven task prioritization.

- **Root package:** `org.alterbit.smarttasks`
- **Entrypoint:** `Application.kt`
- **Architecture:** layered — `routes` → `service` → `domain/repository` → `data/repository` (Exposed)

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin 2.3 / JVM 25 |
| Web framework | Ktor 3.4 |
| Database | PostgreSQL 16+ via Exposed ORM 0.61 |
| Migrations | Flyway 10 |
| Auth | JWT (ktor-auth-jwt) |
| DI | Koin 4 |
| Serialization | kotlinx.serialization |
| Testing | Kotest 6.1, Mockk, Testcontainers |
| Build | Gradle Kotlin DSL |

## Architecture Conventions

- **Routes** (`routes/`) — Ktor route handlers only; no business logic; delegate to services
- **Services** (`service/`) — business logic; depend on domain repository interfaces only
- **Domain** (`domain/`) — pure Kotlin models and repository interfaces; no framework dependencies
- **Data** (`data/`) — Exposed-based repository implementations and table definitions
- **DTOs** (`dto/`) — request/response shapes; never leak domain models to the API layer
- **Plugins** (`plugins/`) — Ktor plugin configuration (auth, DI, routing, serialization, status pages)

Never bypass layers. Routes must not call repositories directly. Services must not reference Ktor types.

## Kotlin & Clean Code Rules

- Prefer `val` over `var`; prefer immutable data classes
- Use Kotlin idioms: `let`, `also`, `apply`, `run`, `mapNotNull`, `filterNotNull` where they improve clarity — avoid them when they obscure intent
- Avoid nullability where possible; use `Result` or sealed classes for error modelling
- Keep functions small and single-purpose (max ~20 lines is a guideline, not a hard rule)
- No magic numbers or strings — use named constants or enums
- No commented-out code; no `TODO` left in committed code unless tracked in an issue
- Explicit return types on public functions and properties
- Prefer `sealed class` / `sealed interface` over open inheritance for domain state
- Use `data class` for value objects and DTOs; use `class` for services and repositories

## Ktor Specifics

- Use `call.receive<T>()` with request validation (`ktor-server-request-validation`)
- Always use `call.respond()` — never write raw bytes
- Use `StatusPages` plugin for centralised error handling; do not catch exceptions in routes
- Extract userId from the JWT principal, not from request body
- Use `application.log` (SLF4J) for logging; never use `println`

## Database & Exposed

- All DB access must happen inside `newSuspendedTransaction { }` in repositories
- Never expose `ResultRow` or Exposed DSL types outside the `data/` layer
- Use `object` for table definitions extending `Table` or `IntIdTable`
- Write Flyway migrations as plain SQL in `src/main/resources/db/migration/`; never alter existing migrations
- Migration naming: `V{n}__{description_with_underscores}.sql`

## Testing

- **Unit tests** in `src/test/kotlin/.../unit/` — use Kotest `FunSpec` or `BehaviorSpec`; mock with Mockk
- **Integration tests** in `src/test/kotlin/.../integration/` — use real PostgreSQL via Testcontainers; no mocking of DB layer
- Run unit tests: `./gradlew test`
- Run integration tests: `./gradlew integrationTest`
- Run all checks: `./gradlew check`
- Test method names describe behaviour, not implementation: `"should return 404 when task not found"` not `"testGetTask"`
- Every service method must have unit tests; every repository must have integration tests
- Aim for ≥ 80% unit test coverage (measured by JaCoCo)

## Security

- Passwords are hashed with bcrypt (`jbcrypt`); plaintext passwords must never be logged or persisted
- JWT claims are the source of truth for the authenticated user's identity
- Enforce user-scoped access in services: always filter by `userId` extracted from the JWT
- Never expose internal error details in API responses — log them server-side, return a generic message to the client
- No secrets in source code; use environment variables (see `.env.example`)

## Error Handling

- Use `StatusPages` for mapping exceptions to HTTP responses
- Define domain-specific exceptions (e.g. `TaskNotFoundException`, `DuplicateCategoryException`) in the `domain/` layer
- Return structured JSON error bodies: `{ "error": "message" }`
- HTTP status codes: 400 bad input, 401 unauthenticated, 403 forbidden, 404 not found, 409 conflict, 500 unexpected

## Code Style

- 4-space indentation; no tabs
- Max line length: 120 characters
- Opening braces on the same line
- One class per file; filename matches class name
- Package structure mirrors the directory structure under `org.alterbit.smarttasks`
- Imports: no wildcard imports
