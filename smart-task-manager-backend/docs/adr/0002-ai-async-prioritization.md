# 0002 — Async Fire-and-Forget AI Prioritization

**Date:** 2026-04-13
**Status:** Accepted

## Context

Calling an AI provider (e.g. OpenAI) synchronously in an HTTP request handler introduces multiple
problems:

- AI provider p99 latency can be several seconds, far above the `< 100 ms` target for standard
  API responses (PRD non-functional requirement)
- A provider timeout or outage would cause the prioritization endpoint to fail with a 5xx error,
  degrading perceived API reliability
- Blocking a coroutine for the duration of an AI call wastes a thread from the connection pool on
  a task that has no immediate user-facing consequence

The prioritization score is a background enrichment — the user does not need to wait for it to proceed
with viewing or editing their tasks.

## Decision

`AiPrioritizationService.enqueueTask` and `enqueueAll` perform the rate-limit check synchronously (fast,
in-memory), then launch the actual AI call in a Kotlin coroutine on an application-scoped
`CoroutineScope`. The HTTP response is always `202 Accepted`, returned before the AI call begins.

The coroutine scope uses `SupervisorJob() + Dispatchers.IO` and is cancelled on `ApplicationStopped`
to prevent background work from outliving the server process. Failures inside the coroutine are caught,
logged, and silently dropped — the task's `aiPriorityScore` is simply not updated.

## Alternatives Considered

| Option | Reason rejected |
|---|---|
| **Synchronous blocking call** | HTTP response time is at the mercy of AI provider latency (typically 1–5 s); provider outage means 503 for a non-critical feature; violates the `< 100 ms` p99 target. |
| **External message queue (e.g. Kafka, RabbitMQ)** | Durable, horizontally scalable, and supports retries — but introduces a hard infrastructure dependency for a feature that does not require delivery guarantees strong enough to justify the operational cost for v1. Can be adopted later if reliability demands it. |
| **Kotlin `Channel` / `Flow`-based internal queue** | More structured than raw `launch`, but the added complexity is not warranted when the only consumer is the AI client; losing in-flight work on restart is acceptable for a best-effort prioritization feature. |
| **Scheduled batch job** | Decouples scoring from user actions entirely, but removes the ability to score a single task on demand and adds a cron dependency. |

## Consequences

**Positive:**

- Prioritization endpoints respond in milliseconds regardless of AI provider latency
- Provider outages do not degrade the core CRUD API
- The implementation is simple: a single `scope.launch { }` block with a `try/catch`

**Trade-offs / Risks:**

- Scores are not immediately available after the `202` response; clients must poll `GET /tasks/{id}` or
  `GET /tasks` to observe the updated `aiPriorityScore`
- Work in flight when the server restarts is silently lost — users can retrigger prioritization
- Failures are only visible in server logs; there is no retry mechanism or dead-letter queue
- The `CoroutineScope` uses `Dispatchers.IO`, which shares a thread pool; a very large batch could
  saturate the pool if the AI provider is slow to respond
