# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- `domain/exception/DomainExceptions.kt` — typed domain exceptions (`TaskNotFoundException`,
  `CategoryNotFoundException`, `UserNotFoundException`, `CategoryNotOwnedException`,
  `CategoryAlreadyExistsException`, `EmailAlreadyRegisteredException`, `InvalidCredentialsException`,
  `RateLimitExceededException`, `InvalidInputException`) replacing ad-hoc string throws
- `AuthService` — dedicated service for minting JWT tokens; keeps token creation logic out of route
  handlers and makes it independently testable
- `HealthService` — encapsulates the `SELECT 1` database probe so `HealthRoutes` has no Exposed imports
- `AiProviderClient` interface in `domain/client/` — separates the AI scoring contract from the Ktor
  HTTP implementation; enables mocking in unit tests
- `OpenAiProviderClient` in `data/ai/` — concrete implementation of `AiProviderClient` that calls the
  OpenAI-compatible chat completions endpoint
- `util/Constants.kt` — named constants for `JWT_AUTH_SCHEME`, `MAX_PAGE_LIMIT`, `DEFAULT_PAGE_LIMIT`,
  and `MIN_PAGE`; removes magic numbers from route handlers

### Changed

- `README.md`: added **Swagger UI** section documenting the `/swagger` URL, JWT authentication
  workflow, and the `SWAGGER_ENABLED=false` production toggle; added `SWAGGER_ENABLED` row to the
  Configuration table
- `TaskRepository.updateAiScore` now requires a `userId` parameter; scores can only be written by the
  task's owner, preventing cross-user AI score injection
- JWT minting logic moved from `AuthRoutes` into `AuthService.createToken`; route handler is now thin
- `HealthRoutes` decoupled from Exposed — readiness check delegated to `HealthService`
- `AiPrioritizationService` coroutine scope tied to the Ktor application lifecycle (`ApplicationStopped`
  event cancels the scope), preventing background goroutines from outliving the server
- `CategoryListResponse.total` changed from `Int` to `Long` to match `TaskListResponse.total` and
  accommodate large data sets without overflow
- All routes rely on `StatusPages` for exception-to-HTTP mapping; no more `try/catch` blocks in route
  handlers

### Security

- Removed hardcoded database credentials from `application.conf`; `DB_USER` and `DB_PASSWORD` are now
  required environment variables with no fallback defaults
- `.env.example` added to the repository as a template; `.env` (with real secrets) remains gitignored
- `userId` scoping enforced on `updateAiScore` — the AI service can only update scores for tasks owned
  by the triggering user

## [1.0.0] - 2026-04-13

Initial release.

### Added

- JWT authentication (`POST /auth/register`, `POST /auth/login`)
- User profile management (`GET /users/me`, `PUT /users/me`, `DELETE /users/me`)
- Task CRUD with filtering, sorting, and pagination
- Task category management
- AI prioritization via OpenAI-compatible API (`POST /tasks/{id}/prioritize`,
  `POST /tasks/prioritize-all`)
- Per-user AI call rate limiting (10 calls per 60-second window)
- Full AI decision audit log (`ai_prioritization_logs` table)
- Health and readiness endpoints (`GET /health`, `GET /ready`)
- Flyway-managed schema with four migrations (users, task_categories, tasks, ai_prioritization_logs)
- Testcontainers integration tests against real PostgreSQL
