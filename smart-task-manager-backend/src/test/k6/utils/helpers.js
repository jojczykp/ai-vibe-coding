/**
 * helpers.js — shared constants, header builders, and response-parsing utilities
 * used across all k6 test files.
 */

/** Base URL is read from the k6 environment at import time; falls back to localhost. */
export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

// ---------------------------------------------------------------------------
// Header factories
// ---------------------------------------------------------------------------

/** JSON request headers without authentication. */
export function jsonHeaders() {
  return { 'Content-Type': 'application/json' };
}

/** JSON request headers that include a Bearer token. */
export function authHeaders(token) {
  return {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${token}`,
  };
}

// ---------------------------------------------------------------------------
// JSON helpers
// ---------------------------------------------------------------------------

/**
 * Safely parse a k6 Response body as JSON.
 * Returns null (instead of throwing) when the body is empty or malformed so
 * that test assertions can surface a meaningful check failure rather than a
 * script crash.
 */
export function parseJson(response) {
  try {
    return response.json();
  } catch (_) {
    return null;
  }
}

// ---------------------------------------------------------------------------
// Unique-value generators
// ---------------------------------------------------------------------------

/**
 * Produces an RFC-4122-looking random hex string that is good enough to
 * guarantee uniqueness within a single k6 test run without relying on
 * Node.js-specific APIs (k6 runs on Goja, not Node).
 */
export function randomHex(length) {
  const chars = '0123456789abcdef';
  let result = '';
  for (let i = 0; i < length; i++) {
    result += chars[Math.floor(Math.random() * 16)];
  }
  return result;
}

/**
 * Returns a random hex colour string like `#3a7fcd`.
 */
export function randomColor() {
  return `#${randomHex(6)}`;
}

/**
 * Generates a unique email address for smoke tests where a fresh user is
 * registered once per script invocation.
 *
 * Example: smoke_4f2a1b3c@example.com
 */
export function uniqueEmail(prefix) {
  return `${prefix}_${randomHex(8)}@example.com`;
}

/**
 * Generates a unique email address for load / stress / spike tests where many
 * VUs run in parallel.  Combines __VU (virtual user index) and __ITER
 * (iteration counter within that VU) so every call produces a distinct address
 * even if the same VU re-registers across iterations.
 *
 * Example: perf_vu3_iter0@example.com
 */
export function vuEmail(prefix) {
  return `perf_${prefix}_vu${__VU}_iter${__ITER}@example.com`;
}

// ---------------------------------------------------------------------------
// Date helpers
// ---------------------------------------------------------------------------

/**
 * Returns an ISO-8601 date string (YYYY-MM-DD) N days from today.
 * Used to build valid `dueDate` values without importing heavy date libraries.
 */
export function futureDateString(daysFromNow) {
  const d = new Date();
  d.setDate(d.getDate() + (daysFromNow || 7));
  return d.toISOString().slice(0, 10); // "YYYY-MM-DD"
}
