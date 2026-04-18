# 0001 — Layered Architecture

**Date:** 2026-04-13
**Status:** Accepted

## Context

The Smart Task Manager needs a codebase structure that:

- allows the business logic to be unit-tested without a running database or HTTP server
- lets the AI provider implementation be swapped (or mocked) without touching services
- prevents Ktor, Exposed, and other framework types from leaking into domain code
- scales to multiple contributors without merge conflicts caused by coupling

An explicit, enforced layer structure answers all of these needs.

## Decision

Organize the codebase into four layers with a strict top-down dependency rule:

1. **Routes** (`routes/`) — Ktor handlers only; no business logic
2. **Services** (`service/`) — business logic; depend on domain interfaces only
3. **Domain** (`domain/`) — pure Kotlin models, repository interfaces, client interface, exceptions; zero
   framework imports
4. **Data** (`data/`) — Exposed repository implementations and AI HTTP client; the only layer that imports
   Ktor client, Exposed, or PostgreSQL driver types

Each layer depends only on the layer directly below it, always through interfaces, never through
concrete implementations.

## Alternatives Considered

| Option | Reason rejected |
|---|---|
| **Single-package "vertical slice" structure** | Easier to navigate for very small projects, but causes the domain to import infrastructure types, making unit testing without a DB impossible. |
| **Hexagonal (ports and adapters) architecture** | Semantically equivalent, but the terminology (port, adapter, driving/driven) adds conceptual overhead not justified by a single-team backend project. |
| **Anemic domain model (logic in repositories)** | Moves validation and orchestration into the data layer, making it untestable without a DB and obscuring where business rules live. |
| **No explicit layering (everything in one package)** | Fast to start but leads to tightly coupled code where adding AI scoring or swapping the DB becomes risky refactoring. |

## Consequences

**Positive:**

- Services can be unit-tested with mocked repository interfaces — no database required
- `AiProviderClient` can be replaced by a stub in tests without changing service code
- Domain exceptions live in the domain layer and are mapped to HTTP responses in one place (`StatusPages`)
- New contributors can follow the layer rule as a clear coding convention

**Trade-offs / Risks:**

- More files and packages than a flat structure — acceptable given the team size and longevity goals
- Some boilerplate: DTOs must be mapped to domain models at the route boundary; domain models must be
  mapped to Exposed `ResultRow`s at the data boundary
- Developers must be disciplined not to shortcut layers (e.g. calling a repository from a route handler);
  this is enforced by code review, not by the compiler
