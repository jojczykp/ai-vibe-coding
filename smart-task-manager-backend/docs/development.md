# Development Guide

How-to guide for developers joining the Smart Task Manager project.

## Local Development Setup

### 1. Install prerequisites

- **JDK 25** — the build is configured with `jvmToolchain(25)`; any JDK 25 distribution works
  (e.g. [Eclipse Temurin](https://adoptium.net/))
- **Docker** — required for integration tests and the simplest way to run PostgreSQL locally
- No other global tools are required; Gradle is invoked via the `./gradlew` wrapper

### 2. Clone and configure

```bash
git clone https://github.com/jojczykp/ai-vibe-coding.git
cd ai-vibe-coding/smart-task-manager-backend
cp .env.example .env
```

Open `.env` and fill in the required variables (all fields marked **Yes** in the
[configuration table](../README.md#configuration)):

- `JWT_SECRET` — at least 32 random characters
- `DB_USER` / `DB_PASSWORD` — must match the PostgreSQL instance below
- `AI_API_KEY` — your OpenAI (or compatible) API key

### 3. Start a local PostgreSQL instance

```bash
docker run --name smart-tasks-db \
  -e POSTGRES_DB=smart_tasks \
  -e POSTGRES_USER=tasks_user \
  -e POSTGRES_PASSWORD=tasks_pass \
  -p 5432:5432 \
  -d postgres:16
```

Update `DB_USER` and `DB_PASSWORD` in your `.env` to match if you changed the values above.

### 4. Apply database migrations

```bash
export $(grep -v '^#' .env | xargs)
./gradlew flywayMigrate
```

Flyway reads `DB_URL`, `DB_USER`, and `DB_PASSWORD` from the environment (configured in `build.gradle.kts`).
Migrations live in `src/main/resources/db/migration/`.

## Running the Application

**Option A — Gradle (recommended during development)**

```bash
export $(grep -v '^#' .env | xargs)
./gradlew run
```

The server starts on `http://localhost:8080` by default. To use a different port, set `PORT` in `.env`.

For hot reload during development:

```bash
./gradlew run -t
```

**Option B — Docker Compose (PostgreSQL + app together)**

```bash
cp .env.example .env          # fill in JWT_SECRET, AI_API_KEY
docker compose up --build -d  # builds the image, starts db + app
docker compose logs -f app    # follow logs
docker compose down           # stop and remove containers
```

`docker-compose.yml` is at the project root. The `DB_URL` is wired automatically to the `db` service —
no manual configuration needed beyond setting the required secrets in `.env`.

## Running Tests

```bash
./gradlew test                  # unit tests — no Docker required
./gradlew integrationTest       # integration tests — Docker must be running
./gradlew e2eTest               # end-to-end tests — Docker must be running
./gradlew check                 # unit + integration + e2e + all other checks
./gradlew jacocoTestReport      # combined coverage report → build/reports/jacoco/
```

> Integration and e2e tests use Testcontainers to start a throwaway PostgreSQL container automatically.
> You do not need to configure any database for these tests — they are fully self-contained.

Test locations:

```
src/test/
├── k6/                         # k6 performance tests (see below)
│   ├── tests/
│   │   ├── smoke.js            # 1 VU — full happy-path validation
│   │   ├── load.js             # 20 VUs — realistic concurrent usage
│   │   ├── stress.js           # up to 100 VUs — saturation finder
│   │   └── spike.js            # burst to 100 VUs — recovery verification
│   └── utils/
│       ├── auth.js             # register + login helpers
│       └── helpers.js          # shared constants, header builders, generators
└── kotlin/org/alterbit/smarttasks/
    ├── unit/                   # Kotest FunSpec / BehaviorSpec with Mockk
    ├── integration/            # Kotest FunSpec with Testcontainers and real PostgreSQL
    └── e2e/                    # Full HTTP happy-path via REST Assured + Testcontainers

```

## Running Performance Tests

Performance tests use [k6](https://k6.io/) and require the application to be **running** before you
start them. Start the server first (see [Running the Application](#running-the-application)).

### Install k6

```bash
brew install k6                 # macOS
```

For Linux or Docker-based installs see [`src/test/k6/README.md`](../src/test/k6/README.md).

### Run a test

```bash
# Smoke — full end-to-end happy path, 1 VU × 1 iteration (~10 s)
k6 run src/test/k6/tests/smoke.js

# Load — realistic concurrent usage, 0 → 20 VUs (~2 min)
k6 run src/test/k6/tests/load.js

# Stress — find the saturation point, 0 → 100 VUs (~4 min)
k6 run src/test/k6/tests/stress.js

# Spike — burst recovery, 1 → 100 → 1 VUs (~1 min)
k6 run src/test/k6/tests/spike.js
```

### Point at a different environment

```bash
BASE_URL=http://staging.example.com:8080 k6 run src/test/k6/tests/smoke.js
```

### Thresholds

| Metric | Smoke | Load | Stress | Spike |
|---|---|---|---|---|
| `http_req_duration` p(95) | < 2 000 ms | < 500 ms | < 2 000 ms | — |
| `http_req_duration` p(99) | — | < 1 000 ms | — | — |
| `http_req_failed` | = 0 % | < 1 % | < 5 % | < 10 % |
| `checks` | = 100 % | > 99 % | > 95 % | > 90 % |

A threshold breach causes k6 to exit with a non-zero exit code, which fails CI steps that gate on it.

See [`src/test/k6/README.md`](../src/test/k6/README.md) for full details and reporting options.

## How to Add a New Feature

Follow the layer order from bottom to top. Never skip a layer.

### Step 1 — Domain model

Add a new data class to `domain/model/` if the feature introduces a new concept. Use `data class` for
value objects. Add enums alongside the model file.

### Step 2 — Domain repository interface

If the feature reads or writes to the database, add or extend the appropriate interface in
`domain/repository/`. Use `suspend fun` for all methods that perform I/O.

### Step 3 — Domain exception (if needed)

If the feature can fail in a domain-specific way, add a typed exception class to
`domain/exception/DomainExceptions.kt`. See [How to Add a New Domain Exception](#how-to-add-a-new-domain-exception).

### Step 4 — Exposed table (if a new table is needed)

Add an `object` extending `Table` or `UUIDTable` to `data/table/`. Add a Flyway migration — see
[How to Write a Flyway Migration](#how-to-write-a-flyway-migration).

### Step 5 — Repository implementation

Add or extend the `Exposed*Repository` in `data/repository/`. Wrap all DB access in
`newSuspendedTransaction { }`. Never expose `ResultRow` or Exposed DSL types outside this package.

### Step 6 — Service

Add or extend the service in `service/`. Services depend on domain interfaces, not concrete
implementations. Input validation goes here (throw `InvalidInputException` for bad input). The service
must receive `userId` from the route layer and scope all queries by it.

### Step 7 — Route handler

Add or extend the route handler in `routes/`. Route handlers must:
- Parse the request body with `call.receive<T>()`
- Extract `userId` with `call.userId()` (never from the request body)
- Delegate all logic to a service
- Respond with `call.respond()`
- Not catch exceptions — let `StatusPages` handle them

### Step 8 — Register new exception in StatusPages (if added)

Map the new exception to an HTTP status code in `plugins/StatusPages.kt`.

### Step 9 — Wire in DependencyInjection (if new service or repository)

Register new singletons in `plugins/DependencyInjection.kt`.

### Step 10 — Tests

- Unit test every service method in `src/test/kotlin/.../unit/`
- Integration test every repository method in `src/test/kotlin/.../integration/`
- Test method names must describe behaviour: `"should return 404 when task not found"`

## How to Write a Flyway Migration

1. Create a new `.sql` file in `src/main/resources/db/migration/` following the naming convention:

   ```
   V{n}__{description_with_underscores}.sql
   ```

   Example: `V5__add_task_tags.sql`

2. Write plain SQL. Flyway applies migrations in version order and tracks applied versions in the
   `flyway_schema_history` table.

3. **Never alter or delete an existing migration file.** Once a migration has been applied, it must
   not change. If you need to correct a mistake, write a new migration.

4. Apply the migration locally:

   ```bash
   export $(grep -v '^#' .env | xargs)
   ./gradlew flywayMigrate
   ```

5. Integration tests run `flywayMigrate` automatically via `DatabaseFactory.init()`.

## How to Add a New Domain Exception

1. Open `src/main/kotlin/org/alterbit/smarttasks/domain/exception/DomainExceptions.kt`.

2. Add a new exception class with a KDoc comment explaining which HTTP status it maps to:

   ```kotlin
   /** Thrown when a tag is not found. Maps to HTTP 404. */
   class TagNotFoundException(message: String = "Tag not found") : RuntimeException(message)
   ```

3. Add the handler in `plugins/StatusPages.kt`:

   ```kotlin
   exception<TagNotFoundException> { call, cause ->
       call.respond(HttpStatusCode.NotFound, error("NOT_FOUND", cause.message ?: "Tag not found"))
   }
   ```

4. Throw the exception from the appropriate service or route handler. Do not catch it — let
   `StatusPages` handle it.

## Troubleshooting

### `integrationTest` fails immediately with "Docker not found" or connection refused

Docker must be running before you invoke `./gradlew integrationTest`. Start Docker Desktop (macOS/Windows)
or the Docker daemon (Linux) and retry.

If you use a non-standard Docker socket location, set the `DOCKER_SOCKET` environment variable before
running Gradle:

```bash
DOCKER_SOCKET=/home/user/.docker/run/docker.sock ./gradlew integrationTest
```

### Application crashes at startup with `ApplicationConfigurationException`

`JWT_SECRET`, `DB_USER`, `DB_PASSWORD`, or `AI_API_KEY` is missing from the environment. The HOCON
config uses `${?VAR}` substitution for these variables and has no fallback. Make sure you have exported
the variables from your `.env` file:

```bash
export $(grep -v '^#' .env | xargs)
./gradlew run
```

### `flywayMigrate` fails with "Unable to obtain connection"

The PostgreSQL container is not running, or `DB_URL` / `DB_USER` / `DB_PASSWORD` do not match the
running instance. Verify the container is up:

```bash
docker ps | grep smart-tasks-db
```

### Unit tests fail with ByteBuddy / MockK errors on JVM 25

The build already sets `-Dnet.bytebuddy.experimental=true` and attaches the `byte-buddy-agent` for
JVM 25 compatibility. If tests fail with `IllegalAccessException` or ByteBuddy errors, ensure you are
running `./gradlew test` through the Gradle wrapper and not invoking the test runner directly with an
unsupported JVM.
