# 🧠 Smart Task Manager

A production-ready Kotlin backend application that uses AI to intelligently prioritize tasks. Built with Ktor, Coroutines, and PostgreSQL — designed for high performance, testability, and clean architecture.

---

## ✨ Features

- 🔐 **JWT Authentication** — Secure registration and login
- ✅ **Task CRUD** — Full lifecycle management of tasks with status and priority tracking
- 🗂️ **Task Categories** — Organize tasks with custom color-coded categories
- 🤖 **AI Prioritization** — Trigger AI scoring on individual tasks or the entire backlog
- 🔍 **Advanced Filtering & Sorting** — Filter by status, category, due date; sort by priority, score, or date
- 📋 **Audit Logs** — Every AI prioritization decision is logged with full input/output snapshots
- ❤️ **Health & Readiness Probes** — Kubernetes-ready endpoints

---

## 🛠️ Tech Stack

| Layer              | Technology                  | Version  |
|--------------------|-----------------------------|----------|
| Language           | Kotlin                      | 2.3      |
| Build Tool         | Gradle (Kotlin DSL)         | 9.4.1    |
| Web Framework      | Ktor                        | 3.4.0    |
| Async Runtime      | Kotlin Coroutines           | 1.10.x   |
| JVM                | Java                        | 25       |
| Database           | PostgreSQL                  | 16+      |
| ORM                | JetBrains Exposed           | 0.61.x   |
| DB Migrations      | Flyway                      | 10.x     |
| Auth               | JWT (ktor-auth-jwt)         | 3.4.0    |
| HTTP Client        | Ktor Client (CIO)           | 3.4.0    |
| Serialization      | kotlinx.serialization       | 1.8.x    |
| Dependency Injection | Koin                      | 4.x      |
| Testing Framework  | Kotest                      | 6.1      |
| Integration Tests  | Testcontainers              | 2.0.4    |
| Logging            | Logback / SLF4J             | 1.5.x    |

---

## 📋 Prerequisites

- **JDK 25** (Java 25 bytecode generation is natively supported by Kotlin 2.3)
- **Docker** (for local PostgreSQL and Testcontainers)
- **Gradle 9.4.1** (or use the included `./gradlew` wrapper)
- An **AI provider API key** (OpenAI-compatible endpoint)

---

## 🚀 Getting Started

### 1. Clone the repository

```bash
git clone https://github.com/your-org/smart-task-manager.git
cd smart-task-manager
```

### 2. Start PostgreSQL via Docker

```bash
docker run --name smart-tasks-db \
  -e POSTGRES_DB=smart_tasks \
  -e POSTGRES_USER=tasks_user \
  -e POSTGRES_PASSWORD=tasks_pass \
  -p 5432:5432 \
  -d postgres:16
```

### 3. Configure environment variables

Copy the example env file and fill in your values:

```bash
cp .env.example .env
```

| Variable               | Description                                 | Example                          |
|------------------------|---------------------------------------------|----------------------------------|
| `DB_URL`               | JDBC connection URL                         | `jdbc:postgresql://localhost:5432/smart_tasks` |
| `DB_USER`              | Database username                           | `tasks_user`                     |
| `DB_PASSWORD`          | Database password                           | `tasks_pass`                     |
| `JWT_SECRET`           | Secret key for signing JWTs                 | `your-very-secret-key-32chars+`  |
| `JWT_ISSUER`           | JWT issuer claim                            | `smart-task-manager`             |
| `JWT_AUDIENCE`         | JWT audience claim                          | `smart-task-manager-users`       |
| `JWT_EXPIRY_SECONDS`   | Token lifetime in seconds                   | `86400`                          |
| `AI_API_URL`           | OpenAI-compatible API base URL              | `https://api.openai.com/v1`      |
| `AI_API_KEY`           | AI provider API key                         | `sk-...`                         |
| `AI_MODEL`             | Model name to use for prioritization        | `gpt-4o`                         |
| `PORT`                 | Server listening port                       | `8080`                           |

### 4. Run database migrations

```bash
./gradlew flywayMigrate
```

### 5. Run the application

```bash
./gradlew run
```

The server will start on `http://localhost:8080`.

---

## 🧪 Running Tests

### Unit tests

```bash
./gradlew test
```

### Integration tests (requires Docker)

Integration tests use **Testcontainers** to spin up a real PostgreSQL instance automatically — no manual setup required.

```bash
./gradlew integrationTest
```

### All tests with coverage report

```bash
./gradlew check jacocoTestReport
```

Coverage report will be generated at `build/reports/jacoco/test/html/index.html`.

---

## 📡 API Endpoints Overview

All endpoints (except auth and health) require a `Bearer` JWT token in the `Authorization` header.

### Authentication

| Method | Path                | Description              |
|--------|---------------------|--------------------------|
| POST   | `/auth/register`    | Register a new user      |
| POST   | `/auth/login`       | Login and receive JWT    |

### Users

| Method | Path                | Description              |
|--------|---------------------|--------------------------|
| GET    | `/users/me`         | Get current user profile |
| PUT    | `/users/me`         | Update current user      |
| DELETE | `/users/me`         | Delete account           |

### Tasks

| Method | Path                        | Description                        |
|--------|-----------------------------|------------------------------------|
| GET    | `/tasks`                    | List tasks (filterable/sortable)   |
| POST   | `/tasks`                    | Create a new task                  |
| GET    | `/tasks/{id}`               | Get a task by ID                   |
| PUT    | `/tasks/{id}`               | Update a task                      |
| DELETE | `/tasks/{id}`               | Delete a task                      |
| POST   | `/tasks/{id}/prioritize`    | Trigger AI prioritization for task |
| POST   | `/tasks/prioritize-all`     | Trigger AI prioritization for all  |

### Categories

| Method | Path                   | Description               |
|--------|------------------------|---------------------------|
| GET    | `/categories`          | List user categories      |
| POST   | `/categories`          | Create a category         |
| GET    | `/categories/{id}`     | Get category by ID        |
| PUT    | `/categories/{id}`     | Update a category         |
| DELETE | `/categories/{id}`     | Delete a category         |

### Health

| Method | Path         | Description         |
|--------|--------------|---------------------|
| GET    | `/health`    | Liveness probe      |
| GET    | `/ready`     | Readiness probe     |

---

## 🏗️ Architecture Overview

```
┌─────────────────────────────────────────────────────────────┐
│                        Ktor Server                           │
│                                                             │
│  ┌──────────┐   ┌──────────────┐   ┌────────────────────┐  │
│  │  Routes  │──▶│   Services   │──▶│   Repositories     │  │
│  │ (Ktor    │   │ (Business    │   │ (Exposed ORM /     │  │
│  │ routing) │   │  Logic +     │   │  PostgreSQL)       │  │
│  └──────────┘   │  Coroutines) │   └────────────────────┘  │
│                 └──────┬───────┘                            │
│                        │                                    │
│                 ┌──────▼───────┐                            │
│                 │  AI Client   │                            │
│                 │ (Ktor HTTP   │                            │
│                 │  Client CIO) │                            │
│                 └──────────────┘                            │
└─────────────────────────────────────────────────────────────┘
         │                              │
         ▼                              ▼
  ┌─────────────┐               ┌──────────────┐
  │ PostgreSQL  │               │  AI Provider │
  │  Database   │               │   (OpenAI)   │
  └─────────────┘               └──────────────┘
```

### Package Structure

```
src/
├── main/kotlin/org/alterbit/smarttasks/
│   ├── Application.kt               # Entry point, Ktor engine setup
│   ├── config/
│   │   ├── AppConfig.kt             # Environment variable loading
│   │   └── DatabaseConfig.kt        # Exposed + Flyway setup
│   ├── plugins/
│   │   ├── Authentication.kt        # JWT plugin configuration
│   │   ├── Routing.kt               # Route registration
│   │   ├── Serialization.kt         # kotlinx.serialization setup
│   │   ├── StatusPages.kt           # Global error handling
│   │   └── DependencyInjection.kt   # Koin modules
│   ├── domain/
│   │   ├── model/                   # Domain data classes
│   │   └── repository/              # Repository interfaces
│   ├── data/
│   │   ├── table/                   # Exposed table definitions
│   │   └── repository/              # Repository implementations
│   ├── service/
│   │   ├── TaskService.kt
│   │   ├── UserService.kt
│   │   ├── CategoryService.kt
│   │   └── AiPrioritizationService.kt
│   ├── routes/
│   │   ├── AuthRoutes.kt
│   │   ├── TaskRoutes.kt
│   │   ├── CategoryRoutes.kt
│   │   ├── UserRoutes.kt
│   │   └── HealthRoutes.kt
│   └── dto/                         # Request/Response DTOs
├── main/resources/
│   ├── application.conf             # Ktor HOCON config
│   ├── logback.xml                  # Logging config
│   └── db/migration/                # Flyway SQL migrations
└── test/kotlin/org/alterbit/smarttasks/
    ├── unit/                        # Kotest unit specs
    └── integration/                 # Testcontainers integration specs
```

---

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/my-feature`
3. Commit your changes: `git commit -m 'feat: add my feature'`
4. Push to the branch: `git push origin feature/my-feature`
5. Open a Pull Request

---

## 📄 License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.



