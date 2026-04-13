# Product Requirements Document — Smart Task Manager

| Field   | Value            |
|---------|------------------|
| Version | 1.0.0            |
| Status  | Draft            |
| Date    | April 13, 2026   |

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Goals and Success Metrics](#2-goals-and-success-metrics)
3. [Tech Stack](#3-tech-stack)
4. [Functional Requirements](#4-functional-requirements)
5. [Database Schema](#5-database-schema)
6. [API Design](#6-api-design)
7. [AI Prioritization Feature](#7-ai-prioritization-feature)
8. [Non-Functional Requirements](#8-non-functional-requirements)
9. [Testing Strategy](#9-testing-strategy)
10. [Future Enhancements](#10-future-enhancements)

---

## 1. Executive Summary

Smart Task Manager is a production-ready Kotlin backend API that helps users manage tasks intelligently. Beyond standard CRUD operations, the system leverages an AI model (via an OpenAI-compatible API) to score and rank tasks based on urgency, context, and user behaviour — enabling users to focus on what matters most.

The backend is stateless, JWT-secured, and designed to serve mobile apps, web frontends, or other backend services over REST.

---

## 2. Goals and Success Metrics

### Product Goals

- Provide a reliable, fast REST API for task lifecycle management.
- Deliver AI-driven priority scores that meaningfully improve user productivity.
- Maintain full auditability of every AI decision.
- Be deployable on any container-based infrastructure (Docker, Kubernetes).

### Success Metrics

| Metric                              | Target                        |
|-------------------------------------|-------------------------------|
| API p99 response time (non-AI)      | less than 100 ms              |
| AI prioritization p99 latency       | less than 5 s (async)         |
| Unit test coverage                  | >= 80%                        |
| Integration test pass rate          | 100% on main branch           |
| Zero critical security CVEs         | Enforced in CI                |

---

## 3. Tech Stack

| Layer                | Technology              | Version  | Rationale                                                              |
|----------------------|-------------------------|----------|------------------------------------------------------------------------|
| Language             | Kotlin                  | 2.3      | Concise, null-safe; Java 25 bytecode support added in 2.3             |
| JVM                  | Java                    | 25       | Latest release; explicitly supported by Kotlin 2.3                    |
| Build Tool           | Gradle (Kotlin DSL)     | 9.4.1    | Type-safe build scripts; Gradle 9.x compatible with Kotlin 2.3        |
| Web Framework        | Ktor                    | 3.4.0    | Coroutine-native, lightweight, no reflection overhead                  |
| Async Runtime        | Kotlin Coroutines       | 1.10.x   | Structured concurrency; first-class Ktor integration                   |
| Database             | PostgreSQL              | 16+      | ACID, JSONB support, battle-tested at scale                            |
| ORM                  | JetBrains Exposed       | 0.61.x   | Idiomatic Kotlin DSL; coroutine-friendly via newSuspendedTransaction   |
| DB Migrations        | Flyway                  | 10.x     | SQL-based, repeatable, version-controlled schema evolution             |
| Auth                 | JWT (ktor-auth-jwt)     | 3.4.0    | Stateless; aligns with Ktor's auth plugin architecture                 |
| HTTP Client          | Ktor Client (CIO)       | 3.4.0    | Coroutine-native; reuses Ktor engine for AI API calls                  |
| Serialization        | kotlinx.serialization   | 1.8.x    | Compile-time safe; no runtime reflection                               |
| Dependency Injection | Koin                    | 4.x      | Lightweight, Kotlin-idiomatic DI; no annotation processing             |
| Testing              | Kotest                  | 6.1      | Kotlin-first; BDD-style specs and property-based testing               |
| Integration Tests    | Testcontainers          | 2.0.4    | Real PostgreSQL in Docker per test suite; no DB layer mocking          |
| Logging              | Logback / SLF4J         | 1.5.x    | Industry standard; structured JSON logging in production               |

**Root package:** `org.alterbit.smarttasks`

---

## 4. Functional Requirements

### 4.1 Authentication

| ID    | Requirement                                                                                                     |
|-------|-----------------------------------------------------------------------------------------------------------------|
| AU-01 | Users can register with a unique email address and a password (minimum 8 characters).                          |
| AU-02 | Passwords are stored as bcrypt hashes; plaintext is never persisted or logged.                                  |
| AU-03 | Successful login returns a signed JWT with configurable expiry (default 24 h).                                  |
| AU-04 | All endpoints except `/auth/register`, `/auth/login`, `/health`, `/ready` require a valid Bearer JWT.          |
| AU-05 | Expired or invalid tokens return HTTP 401 with a structured error body.                                         |

### 4.2 User Management

| ID    | Requirement                                                                          |
|-------|--------------------------------------------------------------------------------------|
| US-01 | Authenticated users can retrieve their own profile.                                  |
| US-02 | Users can update their display name.                                                 |
| US-03 | Users can delete their account; all associated tasks, categories, and AI logs are cascade-deleted. |
| US-04 | Users cannot access or modify other users' data (enforced by JWT userId claim check).|

### 4.3 Task Management

| ID    | Requirement                                                                                                   |
|-------|---------------------------------------------------------------------------------------------------------------|
| TK-01 | Users can create a task with: `title` (required), `description` (optional), `dueDate` (optional), `categoryId` (optional), `priority` (default MEDIUM). |
| TK-02 | Task status transitions: `TODO -> IN_PROGRESS -> DONE`; any status `-> ARCHIVED`.                            |
| TK-03 | Users can update any mutable field of their own tasks.                                                        |
| TK-04 | Deleting a task is a hard delete; associated `ai_prioritization_logs` are cascade-deleted.                    |
| TK-05 | Task list supports filtering by: `status`, `categoryId`, `dueBefore`, `dueAfter`, `hasAiScore`.              |
| TK-06 | Task list supports sorting by: `createdAt`, `dueDate`, `aiPriorityScore`, `priority`. Default: `createdAt DESC`. |
| TK-07 | Task list is paginated (default page size: 20, max: 100).                                                     |
| TK-08 | `aiPriorityScore` is read-only via standard task endpoints; set only by the AI service.                       |

### 4.4 Category Management

| ID    | Requirement                                                                            |
|-------|----------------------------------------------------------------------------------------|
| CA-01 | Users can create categories with a `name` and an optional `colorHex` (e.g. `#FF5733`).|
| CA-02 | Category names must be unique per user.                                                |
| CA-03 | Deleting a category sets `categoryId` to NULL on all associated tasks (no cascade delete). |
| CA-04 | Users can list, retrieve, update, and delete their own categories.                     |

### 4.5 AI Prioritization

| ID    | Requirement                                                                                                   |
|-------|---------------------------------------------------------------------------------------------------------------|
| AI-01 | Users can trigger AI prioritization for a single task via `POST /tasks/{id}/prioritize`.                     |
| AI-02 | Users can trigger AI prioritization for all non-archived tasks via `POST /tasks/prioritize-all`.             |
| AI-03 | The system calls the configured AI provider and stores the returned score (0.0–100.0) in `aiPriorityScore`.   |
| AI-04 | Each prioritization run creates a record in `ai_prioritization_logs` with full input/output snapshot.         |
| AI-05 | AI calls are made asynchronously using Kotlin Coroutines; API responds immediately with HTTP 202 Accepted.    |
| AI-06 | If the AI provider returns an error, the task score is unchanged and the failure is logged.                   |
| AI-07 | Rate limit: maximum 10 AI calls per user per 60-second window; excess returns HTTP 429.                       |

### 4.6 Health and Readiness

| ID    | Requirement                                                                          |
|-------|--------------------------------------------------------------------------------------|
| HE-01 | `GET /health` returns HTTP 200 when the application process is running.              |
| HE-02 | `GET /ready` returns HTTP 200 only when the database connection pool is healthy.     |
| HE-03 | `GET /ready` returns HTTP 503 when the database is unreachable.                      |

---

## 5. Database Schema

### 5.1 Entity Relationship Overview

```
users
  |-- task_categories  (user_id FK -> users)
  |-- tasks            (user_id FK -> users, category_id FK -> task_categories nullable)
        |-- ai_prioritization_logs  (task_id FK -> tasks, user_id FK -> users)
```

### 5.2 Table: users

| Column        | Type         | Constraints           | Notes                        |
|---------------|--------------|-----------------------|------------------------------|
| id            | UUID         | PK                    | gen_random_uuid()            |
| email         | VARCHAR(255) | NOT NULL, UNIQUE      | Login identifier             |
| password_hash | VARCHAR(255) | NOT NULL              | bcrypt hash (cost 12)        |
| display_name  | VARCHAR(100) | NOT NULL              | Human-readable name          |
| is_active     | BOOLEAN      | NOT NULL DEFAULT TRUE | Soft-disable without deleting|
| created_at    | TIMESTAMPTZ  | NOT NULL DEFAULT now()| Record creation time         |
| updated_at    | TIMESTAMPTZ  | NOT NULL DEFAULT now()| Last modification time       |

```sql
CREATE TABLE users (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email)
);
CREATE INDEX idx_users_email ON users (email);
```

### 5.3 Table: task_categories

| Column     | Type         | Constraints                          | Notes                       |
|------------|--------------|--------------------------------------|-----------------------------|
| id         | UUID         | PK                                   | gen_random_uuid()           |
| user_id    | UUID         | NOT NULL, FK -> users ON DELETE CASCADE | Owning user              |
| name       | VARCHAR(100) | NOT NULL                             | Category label              |
| color_hex  | CHAR(7)      | nullable                             | e.g. #FF5733                |
| created_at | TIMESTAMPTZ  | NOT NULL DEFAULT now()               | Record creation time        |

```sql
CREATE TABLE task_categories (
    id         UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name       VARCHAR(100) NOT NULL,
    color_hex  CHAR(7),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_categories_user_name UNIQUE (user_id, name)
);
CREATE INDEX idx_categories_user_id ON task_categories (user_id);
```

### 5.4 Table: tasks

| Column            | Type            | Constraints                                     | Notes                                    |
|-------------------|-----------------|-------------------------------------------------|------------------------------------------|
| id                | UUID            | PK                                              | gen_random_uuid()                        |
| user_id           | UUID            | NOT NULL, FK -> users ON DELETE CASCADE         | Owning user                              |
| category_id       | UUID            | nullable, FK -> task_categories ON DELETE SET NULL | Cleared when category deleted         |
| title             | VARCHAR(255)    | NOT NULL                                        | Short task title                         |
| description       | TEXT            | nullable                                        | Full task description                    |
| status            | task_status     | NOT NULL DEFAULT 'TODO'                         | Enum: TODO, IN_PROGRESS, DONE, ARCHIVED  |
| priority          | task_priority   | NOT NULL DEFAULT 'MEDIUM'                       | Enum: LOW, MEDIUM, HIGH, CRITICAL        |
| ai_priority_score | DOUBLE PRECISION| nullable                                        | Score 0.0–100.0 set by AI service        |
| due_date          | DATE            | nullable                                        | Target completion date                   |
| created_at        | TIMESTAMPTZ     | NOT NULL DEFAULT now()                          | Record creation time                     |
| updated_at        | TIMESTAMPTZ     | NOT NULL DEFAULT now()                          | Last modification time                   |

```sql
CREATE TYPE task_status   AS ENUM ('TODO', 'IN_PROGRESS', 'DONE', 'ARCHIVED');
CREATE TYPE task_priority AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL');

CREATE TABLE tasks (
    id                UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID            NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category_id       UUID            REFERENCES task_categories(id) ON DELETE SET NULL,
    title             VARCHAR(255)    NOT NULL,
    description       TEXT,
    status            task_status     NOT NULL DEFAULT 'TODO',
    priority          task_priority   NOT NULL DEFAULT 'MEDIUM',
    ai_priority_score DOUBLE PRECISION,
    due_date          DATE,
    created_at        TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ     NOT NULL DEFAULT now()
);

CREATE INDEX idx_tasks_user_status   ON tasks (user_id, status);
CREATE INDEX idx_tasks_user_due_date ON tasks (user_id, due_date);
CREATE INDEX idx_tasks_user_ai_score ON tasks (user_id, ai_priority_score DESC NULLS LAST);
CREATE INDEX idx_tasks_category_id   ON tasks (category_id);
```

### 5.5 Table: ai_prioritization_logs

| Column         | Type             | Constraints                                  | Notes                                           |
|----------------|------------------|----------------------------------------------|-------------------------------------------------|
| id             | UUID             | PK                                           | gen_random_uuid()                               |
| task_id        | UUID             | NOT NULL, FK -> tasks ON DELETE CASCADE      | Task being scored                               |
| user_id        | UUID             | NOT NULL, FK -> users ON DELETE CASCADE      | Denormalised for query efficiency               |
| input_snapshot | JSONB            | NOT NULL                                     | Full task payload sent to AI at time of call    |
| score_output   | DOUBLE PRECISION | NOT NULL                                     | Score returned by AI (0.0–100.0)                |
| reasoning      | TEXT             | nullable                                     | Natural-language explanation from AI            |
| model_version  | VARCHAR(100)     | NOT NULL                                     | e.g. gpt-4o-2025-04                             |
| triggered_at   | TIMESTAMPTZ      | NOT NULL DEFAULT now()                       | When the AI call was made                       |

```sql
CREATE TABLE ai_prioritization_logs (
    id             UUID             PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id        UUID             NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    user_id        UUID             NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    input_snapshot JSONB            NOT NULL,
    score_output   DOUBLE PRECISION NOT NULL,
    reasoning      TEXT,
    model_version  VARCHAR(100)     NOT NULL,
    triggered_at   TIMESTAMPTZ      NOT NULL DEFAULT now()
);

CREATE INDEX idx_ai_logs_task_id ON ai_prioritization_logs (task_id);
CREATE INDEX idx_ai_logs_user_id ON ai_prioritization_logs (user_id, triggered_at DESC);
```

### 5.6 Flyway Migration Files

```
src/main/resources/db/migration/
  V1__create_users.sql
  V2__create_task_categories.sql
  V3__create_tasks.sql
  V4__create_ai_prioritization_logs.sql
```

---

## 6. API Design

### 6.1 Conventions

- **Content-Type:** `application/json`
- **Timestamps:** ISO 8601 UTC — e.g. `2026-04-13T10:00:00Z`
- **IDs:** UUID string
- **Pagination:** query params `page` (1-based, default 1) and `limit` (default 20, max 100)
- **Auth:** `Authorization: Bearer <token>` header required on all protected endpoints

**Standard error body:**
```json
{
  "error": "NOT_FOUND",
  "message": "Task with id 'abc' not found",
  "timestamp": "2026-04-13T10:00:00Z"
}
```

### 6.2 Authentication Endpoints

#### POST /auth/register

Register a new user account.

Request:
```json
{ "email": "user@example.com", "password": "s3cur3P@ss", "displayName": "Jane Doe" }
```

Response `201 Created`:
```json
{ "id": "uuid", "email": "user@example.com", "displayName": "Jane Doe", "createdAt": "2026-04-13T10:00:00Z" }
```

Errors: `400` validation, `409` email already registered.

#### POST /auth/login

Request:
```json
{ "email": "user@example.com", "password": "s3cur3P@ss" }
```

Response `200 OK`:
```json
{ "token": "eyJ...", "expiresAt": "2026-04-14T10:00:00Z" }
```

Errors: `400` validation, `401` invalid credentials.

### 6.3 User Endpoints

#### GET /users/me

Response `200 OK`:
```json
{
  "id": "uuid", "email": "user@example.com", "displayName": "Jane Doe",
  "isActive": true, "createdAt": "2026-04-13T10:00:00Z", "updatedAt": "2026-04-13T10:00:00Z"
}
```

#### PUT /users/me

Request: `{ "displayName": "Jane Smith" }`  
Response `200 OK`: Updated user object.  
Errors: `400` validation.

#### DELETE /users/me

Response `204 No Content`. Cascade-deletes all tasks, categories, and AI logs.

### 6.4 Category Endpoints

#### GET /categories

Response `200 OK`:
```json
{
  "data": [{ "id": "uuid", "name": "Work", "colorHex": "#3498DB", "createdAt": "2026-04-13T10:00:00Z" }],
  "total": 1
}
```

#### POST /categories

Request: `{ "name": "Work", "colorHex": "#3498DB" }`  
Response `201 Created`: Category object.  
Errors: `400` validation, `409` name conflict.

#### GET /categories/{id}

Response `200 OK`: Single category object. Errors: `404`.

#### PUT /categories/{id}

Request: `{ "name": "Work Updated", "colorHex": "#2ECC71" }`  
Response `200 OK`: Updated category object.  
Errors: `400`, `404`, `409`.

#### DELETE /categories/{id}

Response `204 No Content`. Sets `categoryId = NULL` on associated tasks.

### 6.5 Task Endpoints

#### GET /tasks

Query parameters:

| Parameter  | Type    | Description                                          |
|------------|---------|------------------------------------------------------|
| status     | string  | Filter: `TODO`, `IN_PROGRESS`, `DONE`, `ARCHIVED`    |
| categoryId | UUID    | Filter by category                                   |
| dueBefore  | date    | Tasks due before `YYYY-MM-DD`                        |
| dueAfter   | date    | Tasks due after `YYYY-MM-DD`                         |
| hasAiScore | boolean | Filter tasks that have or lack an AI score           |
| sortBy     | string  | `createdAt`, `dueDate`, `aiPriorityScore`, `priority`|
| order      | string  | `asc` or `desc` (default: `desc`)                    |
| page       | int     | Page number (default: 1)                             |
| limit      | int     | Page size (default: 20, max: 100)                    |

Response `200 OK`:
```json
{
  "data": [{
    "id": "uuid", "title": "Finish PRD", "description": "...",
    "status": "IN_PROGRESS", "priority": "HIGH", "aiPriorityScore": 87.4,
    "categoryId": "uuid", "dueDate": "2026-04-20",
    "createdAt": "2026-04-13T10:00:00Z", "updatedAt": "2026-04-13T10:00:00Z"
  }],
  "page": 1, "limit": 20, "total": 1
}
```

#### POST /tasks

Request:
```json
{ "title": "Finish PRD", "description": "...", "priority": "HIGH", "categoryId": "uuid", "dueDate": "2026-04-20" }
```

Response `201 Created`: Task object.  
Errors: `400` validation, `404` categoryId not found.

#### GET /tasks/{id}

Response `200 OK`: Single task object. Errors: `404`.

#### PUT /tasks/{id}

Request (all fields optional):
```json
{ "title": "...", "description": "...", "status": "DONE", "priority": "CRITICAL", "categoryId": "uuid", "dueDate": "2026-04-21" }
```

Response `200 OK`: Updated task object. Errors: `400`, `404`.

#### DELETE /tasks/{id}

Response `204 No Content`. Hard delete; cascade-deletes AI logs.

#### POST /tasks/{id}/prioritize

Trigger async AI prioritization for one task.

Response `202 Accepted`:
```json
{ "message": "Prioritization queued for task 'uuid'", "taskId": "uuid" }
```

Errors: `404` task not found, `429` rate limit exceeded.

#### POST /tasks/prioritize-all

Trigger async AI prioritization for all non-archived tasks.

Response `202 Accepted`:
```json
{ "message": "Prioritization queued for 12 tasks", "taskCount": 12 }
```

Errors: `429` rate limit exceeded.

### 6.6 Health Endpoints

#### GET /health

Response `200 OK`: `{ "status": "UP" }`

#### GET /ready

Response `200 OK`: `{ "status": "READY", "database": "UP" }`  
Response `503 Service Unavailable`: `{ "status": "NOT_READY", "database": "DOWN" }`

---

## 7. AI Prioritization Feature

### 7.1 Input Signals

| Signal        | Description                                       |
|---------------|---------------------------------------------------|
| title         | Task title text                                   |
| description   | Full task description (if present)                |
| priority      | Manual priority set by user                       |
| dueDate       | Days until due date (negative if overdue)         |
| status        | Current task state                                |
| categoryName  | Category label (if assigned)                      |
| createdAt     | Task age in days                                  |

### 7.2 Scoring Contract

The AI provider is instructed via system prompt to respond with:

```json
{ "score": 87.4, "reasoning": "Due in 7 days and marked HIGH priority with a clear deadline." }
```

- `score`: float between 0.0 (lowest) and 100.0 (highest priority)
- `reasoning`: one or two sentence natural-language explanation

### 7.3 Async Coroutine Flow

```
POST /tasks/{id}/prioritize
     |
     v
AiPrioritizationService.enqueue(taskId, userId)
     |
     v (returns HTTP 202 immediately)
     |
launch(Dispatchers.IO) {
    val task   = taskRepository.findById(taskId)
    val result = aiHttpClient.complete(buildPrompt(task))   // Ktor CIO
    taskRepository.updateAiScore(taskId, result.score)
    aiLogRepository.save(AiPrioritizationLog(...))
}
```

### 7.4 Rate Limiting

- Implemented in `AiPrioritizationService` using a per-userId sliding window counter.
- Limit: **10 AI calls per user per 60-second window**.
- Excess requests return HTTP 429 with a `Retry-After` header.
- In v1 the counter is in-memory; v2 will move to Redis for horizontal scaling.

### 7.5 Error Handling

| Scenario                       | Behaviour                                                     |
|--------------------------------|---------------------------------------------------------------|
| AI provider timeout            | Log warning; task score unchanged; no log entry created       |
| AI returns malformed JSON      | Log error; task score unchanged; no log entry created         |
| Score out of range             | Clamp to [0.0, 100.0]; save log with clamped value            |
| DB write failure after AI call | Log error; retry once; discard result if still failing        |

---

## 8. Non-Functional Requirements

### 8.1 Performance

- Non-AI endpoints: p99 response time under 100 ms at 500 concurrent users.
- HikariCP connection pool: min 5, max 20 connections.
- AI endpoints are fully async — no blocking of the Ktor event loop.

### 8.2 Security

- Passwords hashed with bcrypt (cost factor 12).
- JWTs signed with HMAC-SHA256; secret loaded from environment variable only.
- All user-owned resources validate `userId` from JWT against the resource owner.
- SQL injection prevented by Exposed ORM parameterised queries.
- Sensitive fields (password, JWT secret, AI API key) are never logged.

### 8.3 Observability

- Structured JSON logging via Logback in production (`LOG_FORMAT=json` env var).
- Log levels: `ERROR` for unhandled exceptions, `WARN` for AI failures, `INFO` for request lifecycle.
- `X-Request-Id` correlation header propagated through all log lines per request.

### 8.4 Scalability

- Stateless design — horizontally scalable behind a load balancer.
- UUID PKs avoid distributed ID conflicts.
- Rate limit counter is in-memory in v1; Redis-backed in v2 (see FE-05).

### 8.5 Reliability

- Flyway migrations run automatically on startup; they are idempotent.
- All database access wrapped in Exposed `newSuspendedTransaction`.
- Ktor `StatusPages` plugin converts all unhandled exceptions to structured JSON error responses.

---

## 9. Testing Strategy

### 9.1 Unit Tests — Kotest 6.1

- **Style:** `DescribeSpec` for services and repositories; `FunSpec` for utilities.
- **Scope:** `TaskService`, `AiPrioritizationService`, `UserService`, `CategoryService`, DTO validation.
- AI HTTP client calls are mocked via interface injection (no real network calls).
- **Coverage target:** >= 80% lines, measured by JaCoCo.

Example structure:
```kotlin
describe("TaskService") {
    describe("createTask") {
        it("returns created task with TODO status") { ... }
        it("throws NotFoundException when categoryId does not exist") { ... }
    }
    describe("listTasks") {
        it("filters tasks by status") { ... }
        it("paginates results correctly") { ... }
    }
}
```

### 9.2 Integration Tests — Kotest 6.1 + Testcontainers 2.0.4

- A single `PostgreSQLContainer` starts once per suite via a Kotest `ProjectConfig` listener.
- Flyway migrations run against the container before any test executes.
- Each test rolls back its database transaction on completion — no test data leakage.
- **Scope:** all repository implementations, Flyway schema correctness, full HTTP request/response via Ktor `testApplication`.

```kotlin
class TaskRepositoryIntegrationTest : DescribeSpec({
    describe("findById") {
        it("returns task when it exists") { ... }
        it("returns null when task does not exist") { ... }
    }
})
```

### 9.3 Gradle Task Reference

| Gradle Task                  | Description                                          |
|------------------------------|------------------------------------------------------|
| `./gradlew test`             | Unit tests only                                      |
| `./gradlew integrationTest`  | Integration tests (requires Docker daemon)           |
| `./gradlew check`            | All tests + static analysis                          |
| `./gradlew jacocoTestReport` | Generate HTML coverage report                        |

---

## 10. Future Enhancements

| ID    | Enhancement                                                               | Priority |
|-------|---------------------------------------------------------------------------|----------|
| FE-01 | OAuth2 / social login (Google, GitHub) via `ktor-auth-oauth`             | High     |
| FE-02 | WebSocket push notification when async AI scoring completes              | Medium   |
| FE-03 | Task sharing and collaboration between users                             | Medium   |
| FE-04 | Recurring tasks with cron-style scheduling                               | Medium   |
| FE-05 | Redis-backed rate limiting for horizontal scaling support                | High     |
| FE-06 | AI log retention cleanup job (purge logs older than 90 days)            | Low      |
| FE-07 | Metrics endpoint (Micrometer + Prometheus) for operational dashboards    | High     |
| FE-08 | Refresh token support for sliding sessions                               | Medium   |
| FE-09 | Bulk task import via CSV or JSON                                          | Low      |
| FE-10 | Per-user AI model preference (gpt-4o vs. claude, etc.)                  | Low      |
