# Architecture

Smart Task Manager is a stateless Kotlin backend REST API built on Ktor. It stores task data in PostgreSQL,
delegates AI scoring to an OpenAI-compatible provider, and enforces per-user data isolation through JWT claims.
The codebase is organized in strict layers — HTTP routes, business services, domain interfaces, and data
implementations — so each layer depends only on the layer below it via interfaces, never on concrete
infrastructure types.

## Layered Architecture

```mermaid
graph TD
    A[HTTP Routes<br/>routes/] --> B[Services<br/>service/]
    B --> C[Domain Interfaces<br/>domain/repository/ + domain/client/]
    C --> D[Exposed Repositories + OpenAI HTTP Client<br/>data/repository/ + data/ai/]
    D --> E[(PostgreSQL)]
    D --> F([AI Provider API])
```

Dependency flow is strictly top-down. Routes never call repositories directly. Services never import Ktor
types. Domain interfaces contain no framework dependencies. Data implementations are the only layer that
knows about Exposed ORM or Ktor's HTTP client.

## Data Flow: Typical Request

The sequence below shows a `POST /tasks/{id}/prioritize` call — the most complex path because it involves
both a database read and a fire-and-forget coroutine launch.

```mermaid
sequenceDiagram
    participant Client
    participant TaskRoutes
    participant TaskService
    participant AiPrioritizationService
    participant TaskRepository
    participant AiProviderClient

    Client->>+TaskRoutes: POST /tasks/{id}/prioritize (JWT)
    TaskRoutes->>+TaskService: getById(id, userId)
    TaskService->>+TaskRepository: findById(id, userId)
    TaskRepository-->>-TaskService: Task
    TaskService-->>-TaskRoutes: Task
    TaskRoutes->>+AiPrioritizationService: enqueueTask(id, userId)
    Note over AiPrioritizationService: checkRateLimit(userId)<br/>launch { … } — returns immediately
    AiPrioritizationService-->>-TaskRoutes: (returns, coroutine running in background)
    TaskRoutes-->>-Client: 202 Accepted

    Note over AiPrioritizationService,AiProviderClient: Background coroutine continues…
    AiPrioritizationService->>+AiProviderClient: score([task], userId)
    AiProviderClient->>+ExternalAPI: POST /chat/completions
    ExternalAPI-->>-AiProviderClient: {"score": 87.4, "reasoning": "…"}
    AiProviderClient-->>-AiPrioritizationService: [AiScoreResult]
    AiPrioritizationService->>TaskRepository: updateAiScore(id, userId, 87.4)
    AiPrioritizationService->>AiLogRepository: save(AiPrioritizationLog)
```

For all synchronous CRUD paths (no AI call), the flow stops at `TaskRoutes-->>Client` and the background
coroutine section does not apply.

## Package Descriptions

| Package | Responsibility |
|---|---|
| `routes/` | Ktor route handlers. Parse requests, call services, serialize responses. No business logic. |
| `service/` | Business logic. Input validation, authorization checks, orchestration. Depends on domain interfaces only. |
| `domain/model/` | Pure Kotlin data classes: `Task`, `User`, `TaskCategory`, `AiPrioritizationLog`. No framework dependencies. |
| `domain/repository/` | Repository interfaces (`TaskRepository`, `UserRepository`, `CategoryRepository`, `AiLogRepository`) and query types (`TaskFilter`, `TaskSort`, `Page`). |
| `domain/exception/` | Typed domain exceptions (`TaskNotFoundException`, `RateLimitExceededException`, …). Mapped to HTTP status codes in `StatusPages`. |
| `domain/client/` | `AiProviderClient` interface and `AiScoreResult`. Separates domain from the concrete HTTP client. |
| `data/repository/` | Exposed-based implementations of the domain repository interfaces (`ExposedTaskRepository`, …). All DB access is inside `newSuspendedTransaction`. |
| `data/table/` | Exposed `Table` object definitions (`TasksTable`, `UsersTable`, `CategoriesTable`, `AiLogsTable`). Never referenced outside the `data/` layer. |
| `data/ai/` | `OpenAiProviderClient` — implements `AiProviderClient` using Ktor's CIO HTTP client. Sends `POST /chat/completions`, parses the JSON response. |
| `dto/` | Request/response serialization shapes (`CreateTaskRequest`, `TaskResponse`, `ErrorResponse`, …). Decouples the API contract from domain model fields. |
| `plugins/` | Ktor plugin wiring: `Authentication` (JWT), `StatusPages` (exception-to-HTTP mapping), `Routing` (route registration), `Serialization` (kotlinx.serialization), `DependencyInjection` (Koin modules). |
| `config/` | `AppConfig` / `loadAppConfig()` reads environment-backed HOCON config. `DatabaseFactory` initializes HikariCP and runs Flyway migrations. |
| `util/` | Shared constants: `JWT_AUTH_SCHEME`, `MAX_PAGE_LIMIT`, `DEFAULT_PAGE_LIMIT`, `MIN_PAGE`. |

## Key Design Decisions

### Fire-and-forget AI prioritization

`AiPrioritizationService.enqueueTask` and `enqueueAll` return immediately after passing rate-limit checks.
The actual call to the AI provider happens inside a coroutine launched on an application-lifecycle-scoped
`CoroutineScope` (created in `DependencyInjection.kt`, cancelled when the application stops). This means
the HTTP response to the client is always `202 Accepted`, regardless of how long the AI call takes.
See [ADR 0002](adr/0002-ai-async-prioritization.md).

### In-memory rate limiting per user

Each user is allowed at most `rateLimitPerMinute` (default 10) AI calls in a 60-second sliding window.
The call timestamps are stored in a `ConcurrentHashMap<UUID, ArrayDeque<Instant>>` inside
`AiPrioritizationService`. This works correctly on a single node. In a horizontally-scaled deployment,
limits would not be enforced across replicas. See [ADR 0003](adr/0003-in-memory-rate-limiting.md).

### JWT stateless authentication

There is no server-side session. The authenticated user's identity is carried entirely in the JWT `userId`
claim. `Authentication.kt` verifies the signature with HMAC-256 and extracts the claim. Every protected
service method receives `userId` as a parameter and filters data by it, enforcing per-user isolation at
the DB query level.

### Domain exceptions mapped in StatusPages

Services throw typed exceptions from `domain/exception/DomainExceptions.kt` (e.g. `TaskNotFoundException`,
`RateLimitExceededException`). Route handlers do not catch exceptions. `StatusPages.kt` provides a
central mapping from exception type to HTTP status code and structured error body, keeping route handlers
thin and the error contract consistent.

### AiProviderClient interface

The service layer depends on the `AiProviderClient` interface (in `domain/client/`), not on
`OpenAiProviderClient` (in `data/ai/`). This allows the concrete HTTP client to be swapped or mocked
in tests without touching business logic.
