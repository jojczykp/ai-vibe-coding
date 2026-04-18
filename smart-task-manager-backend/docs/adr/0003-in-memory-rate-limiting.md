# 0003 — In-Memory Rate Limiting for AI Calls

**Date:** 2026-04-13
**Status:** Accepted

## Context

The AI provider charges per API call and imposes its own rate limits. Without a client-side rate limiter,
a single user could trigger thousands of AI calls in seconds (e.g. via `POST /tasks/prioritize-all`
on a large task list in a tight loop), causing unexpected cost spikes and potential provider-side
throttling that would affect all users.

The rate limit requirement (PRD AI-07) is: **maximum 10 AI calls per user per 60-second sliding
window**.

## Decision

Implement the rate limiter entirely in `AiPrioritizationService` using a
`ConcurrentHashMap<UUID, ArrayDeque<Instant>>`. Each entry stores the timestamps of recent AI calls
for that user. Before launching any AI coroutine, `checkRateLimit(userId)` removes stale entries
(older than 60 seconds), checks the count, and throws `RateLimitExceededException` if the limit is
reached. On success it records the current timestamp.

`StatusPages` maps `RateLimitExceededException` to HTTP 429 and appends a `Retry-After: 60` response
header.

This approach requires no additional infrastructure components for v1.

> **Known limitation:** The rate limit state lives in the JVM heap. In a horizontally-scaled deployment
> with multiple replicas, each replica maintains its own counter. A user who routes requests to different
> replicas can exceed the intended limit. This is acceptable for the current single-instance deployment
> target; it must be addressed before horizontal scaling is introduced.

## Alternatives Considered

| Option | Reason rejected |
|---|---|
| **Redis-based sliding window (e.g. via Redisson or Lettuce)** | Correct across replicas; atomic increment + TTL makes it trivially scalable. Rejected for v1 because it introduces a Redis dependency (infra, ops, failure mode) for a limit that is not yet required to be globally consistent. Preferred path if horizontal scaling is needed. |
| **Database-backed counter (PostgreSQL `ai_rate_limit` table)** | No new infrastructure, but requires a DB round-trip on every AI enqueue call, adding latency to the hot path and load to the DB for a non-business operation. |
| **Ktor rate-limiting plugin** | `ktor-server-rate-limiting` applies limits at the HTTP route level. It does not distinguish between rate-limiting the HTTP call and rate-limiting the actual AI provider call, and does not fit neatly into the current `StatusPages`-based error handling. |
| **No rate limiting** | Unacceptable: exposes the service to cost abuse and provider-side throttling that degrades all users. |

## Consequences

**Positive:**

- Zero additional infrastructure — the limiter works out of the box on a single node
- No network round-trip on the critical path; the check is a few nanoseconds
- Easy to unit-test: inject a `userId` UUID and assert `RateLimitExceededException` is thrown after
  the configured number of calls

**Trade-offs / Risks:**

- **Not horizontally scalable** — each JVM instance tracks limits independently; a user can bypass
  the limit by spreading requests across replicas
- The `ConcurrentHashMap` grows indefinitely if users make AI calls continuously; inactive users'
  entries are only evicted when they make a new request (stale entries are pruned per-request, not
  on a background timer)
- Replacing this with Redis requires touching `AiPrioritizationService` and wiring a Redis client
  into `DependencyInjection.kt`
