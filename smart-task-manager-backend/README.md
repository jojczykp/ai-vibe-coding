# Smart Task Manager

A production-ready Kotlin backend REST API that helps users manage tasks and uses an AI model to automatically
score and rank them by priority.

> 🤖 This application was vibe coded with [GitHub Copilot](https://github.com/features/copilot) powered by **Claude Sonnet 4.6**.

## Prerequisites

- **JDK 25** — required; configured via `jvmToolchain(25)` in `build.gradle.kts`
- **Docker** — required for integration tests; also the easiest way to run a local PostgreSQL instance
- **PostgreSQL 16+** — can be run via Docker (see Quick Start) or pointed at an existing cluster
- An **OpenAI-compatible AI provider API key** — set in `AI_API_KEY`

## Quick Start

**Prerequisites:** Docker, JDK 25

**Option A — Gradle**
```bash
# 1. Start PostgreSQL
docker run -d --name smart-tasks-db \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -e POSTGRES_DB=smart_tasks \
  -p 5432:5432 \
  postgres:16

# 2. Start the server — migrations run automatically on startup
./gradlew run
```

**Option B — Docker Compose** (builds the image and starts PostgreSQL + app in one step)
```bash
cp .env.example .env   # fill in JWT_SECRET and AI_API_KEY
docker compose up --build -d
```

The server starts on `http://localhost:8080`.

> **Production:** copy `.env.example` to `.env`, fill in `JWT_SECRET`, `DB_USER`, `DB_PASSWORD`, and `AI_API_KEY` with real values before starting.

## Demo

Once the server is running, open **http://localhost:8080/swagger** and follow these steps to explore the API interactively.

### 1 — Register a user
Open `POST /auth/register` → **Try it out**, paste the body below, then **Execute** (expect `201`):
```json
{ "email": "alice@example.com", "password": "s3cr3tpass", "displayName": "Alice" }
```

### 2 — Log in and get your JWT
Open `POST /auth/login` → **Try it out**, same credentials, **Execute**.  
Copy the `token` value from the response.

### 3 — Authorize Swagger
Click the **Authorize 🔓** button (top-right of the page).  
Paste your token into the `BearerAuth` field (no `Bearer` prefix) → **Authorize** → **Close**.

### 4 — Create a category
Open `POST /categories` → **Try it out**:
```json
{ "name": "Work", "colorHex": "#FF5733" }
```
Copy the returned `id`.

### 5 — Create a task
Open `POST /tasks` → **Try it out**:
```json
{
  "title": "Write API docs",
  "description": "Document all endpoints",
  "priority": "HIGH",
  "categoryId": "<id from Step 4>",
  "dueDate": "2026-04-20"
}
```
Replace `<id from Step 4>` with the actual category UUID returned in the previous step. Copy the returned task `id`.

### 6 — List your tasks
Open `GET /tasks` → **Try it out** → **Execute**. Your task appears in the list.

### 7 — AI prioritization *(requires a real `AI_API_KEY`)*
Open `POST /tasks/{id}/prioritize` → **Try it out**, enter the task `id` → **Execute**.  
The response includes an AI-generated `priority` score and `reasoning`.

## Swagger UI

Swagger UI is served at [`http://localhost:8080/swagger`](http://localhost:8080/swagger) once the
server is running. It is enabled by default.

**Authenticating in Swagger UI**

Most endpoints require a JWT. To authenticate:

1. Call `POST /auth/login` (no padlock — it is a public endpoint) and copy the `token` from the
   response body.
2. Click the **Authorize** button (🔓) at the top of the Swagger page.
3. Paste the token into the **Value** field and click **Authorize**.

All subsequent requests sent from Swagger UI will include the `Authorization: Bearer <token>` header
automatically.

> **Production note:** set `SWAGGER_ENABLED=false` to disable the UI entirely. The route is not
> registered and returns 404.

## Running Tests

**Unit tests** (fast, no Docker required):
```bash
./gradlew test
```

**Integration tests** (requires Docker for Testcontainers):
```bash
./gradlew integrationTest
```

**End-to-end tests** (requires Docker — starts a real Ktor server + PostgreSQL):
```bash
./gradlew e2eTest
```

**All tests with coverage report:**
```bash
./gradlew test integrationTest e2eTest jacocoTestReport
```
Coverage report is generated at `build/reports/jacoco/jacocoTestReport/html/index.html`.

> Integration tests use Testcontainers to spin up a real PostgreSQL container automatically.
> Docker must be running before you invoke `integrationTest`.

**Performance tests** (requires [k6](https://k6.io/) and a running server):
```bash
brew install k6                                      # macOS — see src/test/k6/README.md for other platforms

k6 run src/test/k6/tests/smoke.js                   # sanity check (~10 s, 1 VU)
k6 run src/test/k6/tests/load.js                    # realistic load (~2 min, 20 VUs)
k6 run src/test/k6/tests/stress.js                  # saturation finder (~4 min, up to 100 VUs)
k6 run src/test/k6/tests/spike.js                   # burst recovery (~1 min, spike to 100 VUs)
```

Point at a different environment with `BASE_URL`:
```bash
BASE_URL=http://staging.example.com:8080 k6 run src/test/k6/tests/smoke.js
```

See [`src/test/k6/README.md`](src/test/k6/README.md) for full details, threshold definitions, and reporting options.

## Project Structure

```
src/main/kotlin/org/alterbit/smarttasks/
├── Application.kt          # Ktor entry point; wires all plugins
├── config/                 # AppConfig data classes and loadAppConfig(); DatabaseFactory (HikariCP + Flyway)
├── routes/                 # Ktor route handlers — HTTP only, no business logic
├── service/                # Business logic; depends on domain interfaces only
├── domain/
│   ├── model/              # Pure Kotlin domain models (Task, User, TaskCategory, AiPrioritizationLog)
│   ├── repository/         # Repository interfaces (TaskRepository, UserRepository, …)
│   ├── client/             # AiProviderClient interface and AiScoreResult
│   └── exception/          # Typed domain exceptions (TaskNotFoundException, RateLimitExceededException, …)
├── data/
│   ├── table/              # Exposed table object definitions
│   ├── repository/         # Exposed implementations of domain repository interfaces
│   └── ai/                 # OpenAiProviderClient — HTTP calls to the AI provider
├── dto/                    # Request/response shapes; never leaks domain models to the API layer
├── plugins/                # Ktor plugin configuration (auth, DI, routing, serialization, status pages)
└── util/                   # Shared constants (MAX_PAGE_LIMIT, DEFAULT_PAGE_LIMIT, JWT_AUTH_SCHEME, …)
```

## Configuration

All configuration is supplied via environment variables. `application.conf` (HOCON) reads each variable with
`${?VAR_NAME}` substitution and provides defaults where applicable.

| Variable | Required | Default | Description |
|---|---|---|---|
| `PORT` | No | `8080` | Server listening port |
| `JWT_SECRET` | **Yes** | — | HMAC-256 signing secret; use 32+ random characters in production |
| `JWT_ISSUER` | No | `smart-task-manager` | Value of the JWT `iss` claim |
| `JWT_AUDIENCE` | No | `smart-task-manager-users` | Value of the JWT `aud` claim |
| `JWT_EXPIRY_SECONDS` | No | `86400` | Token lifetime in seconds (default 24 h) |
| `DB_URL` | No | `jdbc:postgresql://localhost:5432/smart_tasks` | JDBC connection string |
| `DB_USER` | **Yes** | — | Database username |
| `DB_PASSWORD` | **Yes** | — | Database password |
| `AI_API_KEY` | **Yes** | — | Bearer token for the AI provider |
| `AI_API_URL` | No | `https://api.openai.com/v1` | Base URL of an OpenAI-compatible API |
| `AI_MODEL` | No | `gpt-4o` | Model identifier sent in every chat completion request |
| `SWAGGER_ENABLED` | No | `true` | Set to `false` to disable Swagger UI (recommended in production) |

> **Startup crash:** `JWT_SECRET`, `DB_USER`, `DB_PASSWORD`, and `AI_API_KEY` have no defaults.
> The application will throw at startup if any of these are missing from the environment.

## Known Limitations

- **In-memory rate limiter** — AI call rate limiting (`10 req/min` per user) is tracked in a
  `ConcurrentHashMap` inside `AiPrioritizationService`. This state is not shared across JVM instances,
  so the limit is not enforced correctly in a horizontally-scaled deployment.
  See [ADR 0003](docs/adr/0003-in-memory-rate-limiting.md) for context.
- **No HTTP endpoint for AI logs** — `ai_prioritization_logs` are written to the database and visible
  in server logs, but there is no REST endpoint to query them.
- **No brute-force protection on auth endpoints** — `POST /auth/login` and `POST /auth/register` are
  not rate-limited; repeated failed attempts are not throttled.
- **Request validation plugin present but not fully configured** — `ktor-server-request-validation`
  is on the classpath; field-level validation rules (beyond what `UserService`, `TaskService`, and
  `CategoryService` enforce) have not been wired into the plugin.

## Documentation

- [Architecture](docs/architecture.md)
- [API Reference](docs/api.md)
- [Development Guide](docs/development.md)
- [Architecture Decisions](docs/adr/)
- [Changelog](CHANGELOG.md)

