# API Reference

Complete reference for all HTTP endpoints exposed by Smart Task Manager.

All protected endpoints require a `Bearer` JWT token in the `Authorization` header obtained from
`POST /auth/login`.

## Endpoint Index

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/auth/register` | None | Register a new user account |
| `POST` | `/auth/login` | None | Authenticate and receive a JWT |
| `GET` | `/users/me` | JWT | Get the current user's profile |
| `PUT` | `/users/me` | JWT | Update the current user's display name |
| `DELETE` | `/users/me` | JWT | Delete the current user's account |
| `GET` | `/tasks` | JWT | List tasks with optional filters and sorting |
| `POST` | `/tasks` | JWT | Create a new task |
| `GET` | `/tasks/{id}` | JWT | Get a single task by ID |
| `PUT` | `/tasks/{id}` | JWT | Update a task |
| `DELETE` | `/tasks/{id}` | JWT | Delete a task |
| `POST` | `/tasks/{id}/prioritize` | JWT | Enqueue AI prioritization for a single task |
| `POST` | `/tasks/prioritize-all` | JWT | Enqueue AI prioritization for all non-archived tasks |
| `GET` | `/categories` | JWT | List the current user's categories |
| `POST` | `/categories` | JWT | Create a category |
| `GET` | `/categories/{id}` | JWT | Get a category by ID |
| `PUT` | `/categories/{id}` | JWT | Update a category |
| `DELETE` | `/categories/{id}` | JWT | Delete a category |
| `GET` | `/health` | None | Liveness probe |
| `GET` | `/ready` | None | Readiness probe (includes DB check) |

## Error Response Format

All error responses share the same structure:

```json
{
  "error": "NOT_FOUND",
  "message": "Task not found",
  "timestamp": "2026-04-13T10:00:00Z"
}
```

| Field | Type | Description |
|---|---|---|
| `error` | string | Machine-readable error code (see table below) |
| `message` | string | Human-readable description |
| `timestamp` | string | ISO-8601 UTC instant when the error was generated |

| `error` code | HTTP status | Cause |
|---|---|---|
| `BAD_REQUEST` | 400 | Invalid input, missing required field, malformed UUID or date |
| `UNAUTHORIZED` | 401 | Missing, expired, or invalid JWT |
| `NOT_FOUND` | 404 | Resource does not exist or is not owned by the requesting user |
| `CONFLICT` | 409 | Duplicate email on registration, duplicate category name |
| `RATE_LIMIT_EXCEEDED` | 429 | More than 10 AI calls in a 60-second window; `Retry-After` header included |
| `INTERNAL_ERROR` | 500 | Unexpected server error |

---

## Auth

### POST /auth/register

Register a new user account.

**Auth:** None required

**Request body:**

```json
{
  "email": "alice@example.com",
  "password": "s3cr3tpass",
  "displayName": "Alice"
}
```

| Field | Type | Required | Constraints |
|---|---|---|---|
| `email` | string | Yes | Must contain `@` |
| `password` | string | Yes | Minimum 8 characters |
| `displayName` | string | Yes | 1–100 characters, not blank |

**Responses:**

| Status | Description |
|---|---|
| 201 | Account created successfully |
| 400 | Validation error (invalid email, password too short, blank display name) |
| 409 | Email address is already registered |

**Response body (201):**

```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "email": "alice@example.com",
  "displayName": "Alice",
  "isActive": true,
  "createdAt": "2026-04-13T10:00:00Z",
  "updatedAt": "2026-04-13T10:00:00Z"
}
```

### POST /auth/login

Authenticate with email and password and receive a signed JWT.

**Auth:** None required

**Request body:**

```json
{
  "email": "alice@example.com",
  "password": "s3cr3tpass"
}
```

**Responses:**

| Status | Description |
|---|---|
| 200 | Authentication successful |
| 401 | Incorrect email or password |

**Response body (200):**

```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9…",
  "expiresAt": "2026-04-14T10:00:00Z"
}
```

| Field | Type | Description |
|---|---|---|
| `token` | string | Signed JWT; include as `Authorization: Bearer <token>` on subsequent requests |
| `expiresAt` | string | ISO-8601 UTC instant when the token expires |

---

## Users

All `/users/me` endpoints operate on the user identified by the JWT — there are no user-ID path parameters.

### GET /users/me

Return the current user's profile.

**Auth:** JWT required

**Responses:**

| Status | Description |
|---|---|
| 200 | Profile returned |
| 401 | Invalid or missing token |
| 404 | User record not found (account deleted between token issue and request) |

**Response body (200):**

```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "email": "alice@example.com",
  "displayName": "Alice",
  "isActive": true,
  "createdAt": "2026-04-13T10:00:00Z",
  "updatedAt": "2026-04-13T10:00:00Z"
}
```

### PUT /users/me

Update the current user's display name.

**Auth:** JWT required

**Request body:**

```json
{
  "displayName": "Alice Wonderland"
}
```

| Field | Type | Required | Constraints |
|---|---|---|---|
| `displayName` | string | Yes | 1–100 characters, not blank |

**Responses:**

| Status | Description |
|---|---|
| 200 | Profile updated; updated profile returned |
| 400 | Validation error |
| 401 | Invalid or missing token |
| 404 | User record not found |

**Response body (200):** same shape as `GET /users/me`.

### DELETE /users/me

Delete the current user's account. All associated tasks, categories, and AI logs are cascade-deleted.

**Auth:** JWT required

**Responses:**

| Status | Description |
|---|---|
| 204 | Account deleted |
| 401 | Invalid or missing token |

---

## Tasks

All task endpoints are scoped to the authenticated user. A task belonging to a different user is treated as
not found (HTTP 404) rather than forbidden, to avoid leaking existence information.

### GET /tasks

List the current user's tasks with optional filtering, sorting, and pagination.

**Auth:** JWT required

**Query parameters:**

| Parameter | Type | Default | Description |
|---|---|---|---|
| `status` | string | — | Filter by status: `TODO`, `IN_PROGRESS`, `DONE`, `ARCHIVED` |
| `categoryId` | UUID | — | Filter by category |
| `dueBefore` | date (ISO-8601) | — | Include only tasks due before this date |
| `dueAfter` | date (ISO-8601) | — | Include only tasks due after this date |
| `hasAiScore` | boolean | — | `true` to include only scored tasks; `false` for unscored |
| `sortBy` | string | `CREATED_AT` | Sort field: `CREATED_AT`, `DUE_DATE`, `AI_PRIORITY_SCORE`, `PRIORITY` |
| `order` | string | `desc` | `asc` or `desc` |
| `page` | integer | `1` | Page number (minimum 1) |
| `limit` | integer | `20` | Page size (1–100) |

**Responses:**

| Status | Description |
|---|---|
| 200 | Paginated task list returned |
| 400 | Invalid query parameter value |
| 401 | Invalid or missing token |

**Response body (200):**

```json
{
  "data": [
    {
      "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
      "title": "Write API docs",
      "description": "Document all endpoints",
      "status": "TODO",
      "priority": "HIGH",
      "aiPriorityScore": 87.4,
      "categoryId": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
      "dueDate": "2026-04-20",
      "createdAt": "2026-04-13T10:00:00Z",
      "updatedAt": "2026-04-13T10:00:00Z"
    }
  ],
  "page": 1,
  "limit": 20,
  "total": 42
}
```

### POST /tasks

Create a new task.

**Auth:** JWT required

**Request body:**

```json
{
  "title": "Write API docs",
  "description": "Document all endpoints",
  "priority": "HIGH",
  "categoryId": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
  "dueDate": "2026-04-20"
}
```

| Field | Type | Required | Constraints |
|---|---|---|---|
| `title` | string | Yes | 1–255 characters, not blank |
| `description` | string | No | — |
| `priority` | string | No | `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`; default `MEDIUM` |
| `categoryId` | UUID | No | Must be a category owned by the requesting user |
| `dueDate` | string | No | ISO-8601 local date, e.g. `2026-04-20` |

**Responses:**

| Status | Description |
|---|---|
| 201 | Task created; task object returned |
| 400 | Validation error (blank title, title too long, invalid priority, malformed date) |
| 401 | Invalid or missing token |
| 404 | `categoryId` not found or not owned by the requesting user |

**Response body (201):** same shape as a single item in `GET /tasks`.

### GET /tasks/{id}

Get a single task by its UUID.

**Auth:** JWT required

**Path parameters:**

| Parameter | Type | Description |
|---|---|---|
| `id` | UUID | Task identifier |

**Responses:**

| Status | Description |
|---|---|
| 200 | Task returned |
| 400 | Malformed UUID |
| 401 | Invalid or missing token |
| 404 | Task not found or not owned by the requesting user |

**Response body (200):** same shape as a single item in `GET /tasks`.

### PUT /tasks/{id}

Update one or more fields of a task. Only supplied fields are changed; omitted fields are left unchanged.

**Auth:** JWT required

**Path parameters:**

| Parameter | Type | Description |
|---|---|---|
| `id` | UUID | Task identifier |

**Request body:**

```json
{
  "title": "Updated title",
  "description": "New description",
  "status": "IN_PROGRESS",
  "priority": "CRITICAL",
  "categoryId": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
  "dueDate": "2026-04-25"
}
```

All fields are optional. Valid `status` values: `TODO`, `IN_PROGRESS`, `DONE`, `ARCHIVED`.

**Responses:**

| Status | Description |
|---|---|
| 200 | Task updated; updated task returned |
| 400 | Validation error |
| 401 | Invalid or missing token |
| 404 | Task not found or not owned by the requesting user |

**Response body (200):** same shape as a single item in `GET /tasks`.

### DELETE /tasks/{id}

Hard-delete a task and its associated AI prioritization logs.

**Auth:** JWT required

**Path parameters:**

| Parameter | Type | Description |
|---|---|---|
| `id` | UUID | Task identifier |

**Responses:**

| Status | Description |
|---|---|
| 204 | Task deleted |
| 400 | Malformed UUID |
| 401 | Invalid or missing token |
| 404 | Task not found or not owned by the requesting user |

### POST /tasks/{id}/prioritize

Enqueue AI prioritization for a single task. Returns immediately with `202 Accepted`; the score is
written to `aiPriorityScore` asynchronously.

**Auth:** JWT required

**Path parameters:**

| Parameter | Type | Description |
|---|---|---|
| `id` | UUID | Task identifier |

**Responses:**

| Status | Description |
|---|---|
| 202 | Prioritization enqueued |
| 400 | Malformed UUID |
| 401 | Invalid or missing token |
| 404 | Task not found or not owned by the requesting user |
| 429 | Rate limit exceeded (max 10 AI calls per 60 s per user); `Retry-After: 60` header included |

**Response body (202):**

```json
{
  "message": "Prioritization queued for task '3fa85f64-5717-4562-b3fc-2c963f66afa6'",
  "taskId": "3fa85f64-5717-4562-b3fc-2c963f66afa6"
}
```

### POST /tasks/prioritize-all

Enqueue AI prioritization for all non-archived tasks owned by the current user. Returns immediately with
`202 Accepted`; scores are written asynchronously.

**Auth:** JWT required

> This endpoint is matched before `POST /tasks/{id}` in the routing table to avoid a routing conflict.

**Responses:**

| Status | Description |
|---|---|
| 202 | Prioritization enqueued for all non-archived tasks |
| 401 | Invalid or missing token |
| 429 | Rate limit exceeded; `Retry-After: 60` header included |

**Response body (202):**

```json
{
  "message": "Prioritization queued for 12 tasks",
  "taskCount": 12
}
```

| Field | Type | Description |
|---|---|---|
| `message` | string | Human-readable confirmation |
| `taskCount` | integer | Number of tasks enqueued (not the number successfully scored) |

---

## Categories

Category names must be unique per user. Deleting a category sets `categoryId` to `null` on all
associated tasks — tasks are not deleted.

### GET /categories

List all categories belonging to the current user.

**Auth:** JWT required

**Responses:**

| Status | Description |
|---|---|
| 200 | Category list returned |
| 401 | Invalid or missing token |

**Response body (200):**

```json
{
  "data": [
    {
      "id": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
      "name": "Work",
      "colorHex": "#FF5733",
      "createdAt": "2026-04-13T10:00:00Z"
    }
  ],
  "total": 1
}
```

### POST /categories

Create a new category.

**Auth:** JWT required

**Request body:**

```json
{
  "name": "Work",
  "colorHex": "#FF5733"
}
```

| Field | Type | Required | Constraints |
|---|---|---|---|
| `name` | string | Yes | 1–100 characters, not blank; must be unique for the user |
| `colorHex` | string | No | Must match `#RRGGBB` (exactly 7 characters including `#`) |

**Responses:**

| Status | Description |
|---|---|
| 201 | Category created; category object returned |
| 400 | Validation error (blank name, name too long, invalid color format) |
| 401 | Invalid or missing token |
| 409 | A category with this name already exists for the user |

**Response body (201):** same shape as a single item in `GET /categories`.

### GET /categories/{id}

Get a single category by its UUID.

**Auth:** JWT required

**Responses:**

| Status | Description |
|---|---|
| 200 | Category returned |
| 400 | Malformed UUID |
| 401 | Invalid or missing token |
| 404 | Category not found or not owned by the requesting user |

**Response body (200):** same shape as a single item in `GET /categories`.

### PUT /categories/{id}

Update a category's name and/or color.

**Auth:** JWT required

**Request body:**

```json
{
  "name": "Personal",
  "colorHex": "#3498DB"
}
```

Both fields are required in the request body. To keep the existing color, repeat its current value.

**Responses:**

| Status | Description |
|---|---|
| 200 | Category updated; updated category returned |
| 400 | Validation error |
| 401 | Invalid or missing token |
| 404 | Category not found or not owned by the requesting user |
| 409 | Another category with this name already exists for the user |

**Response body (200):** same shape as a single item in `GET /categories`.

### DELETE /categories/{id}

Delete a category. Associated tasks have their `categoryId` set to `null`; the tasks themselves are
not deleted.

**Auth:** JWT required

**Responses:**

| Status | Description |
|---|---|
| 204 | Category deleted |
| 400 | Malformed UUID |
| 401 | Invalid or missing token |
| 404 | Category not found or not owned by the requesting user |

---

## Health

Health endpoints require no authentication and are intended for load balancer and orchestrator probes.

### GET /health

Liveness probe — confirms the application process is running.

**Auth:** None required

**Responses:**

| Status | Description |
|---|---|
| 200 | Application is running |

**Response body (200):**

```json
{ "status": "UP" }
```

### GET /ready

Readiness probe — confirms the application can reach the database.

**Auth:** None required

**Responses:**

| Status | Description |
|---|---|
| 200 | Application is ready to serve traffic |
| 503 | Database is unreachable |

**Response body (200):**

```json
{ "status": "READY", "database": "UP" }
```

**Response body (503):**

```json
{ "status": "NOT_READY", "database": "DOWN" }
```
