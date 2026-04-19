/**
 * spike.js — Spike test for the Smart Task Manager API
 *
 * Purpose : Simulate a sudden, extreme burst of traffic to verify that:
 *   1. The server does not crash or become permanently unavailable.
 *   2. Response quality degrades gracefully during the spike.
 *   3. The system fully recovers once traffic returns to normal.
 *
 * Stages:
 *   1 VU  for  10 s  — baseline (confirm the server is healthy before the spike)
 *   → spike to 100 VUs over 5 s  — abrupt traffic burst
 *   100 VUs held for  30 s  — sustained spike
 *   → drop to 1 VU over 5 s  — traffic collapses back
 *   1 VU  for  10 s  — recovery window (confirm the server is still responding)
 *
 * Thresholds (tolerant — spikes WILL degrade performance):
 *   http_req_failed < 10 %  — the server must not completely fall over
 *   checks          > 90 %  — majority of assertions should still pass
 *
 * How to interpret results:
 *   - Watch the `http_req_duration` trend chart: latency should return to
 *     pre-spike levels during the recovery window.
 *   - A spike in http_req_failed that does NOT recover signals a crash or
 *     connection-pool exhaustion that requires a restart.
 *   - Compare checks pass-rate before, during, and after the spike to confirm
 *     the server continues to return correct responses post-burst.
 *
 * Run: k6 run src/test/k6/tests/spike.js
 *      BASE_URL=http://staging:8080 k6 run src/test/k6/tests/spike.js
 */

import http from 'k6/http';
import { check, sleep } from 'k6';
import { registerAndLogin } from '../utils/auth.js';
import {
  BASE_URL,
  authHeaders,
  parseJson,
  vuEmail,
  futureDateString,
} from '../utils/helpers.js';

// ---------------------------------------------------------------------------
// Test configuration
// ---------------------------------------------------------------------------
export const options = {
  stages: [
    // ── Pre-spike baseline ─────────────────────────────────────────────────
    { duration: '10s', target: 1   }, // Single VU — confirm healthy baseline

    // ── Spike ──────────────────────────────────────────────────────────────
    { duration: '5s',  target: 100 }, // Abrupt ramp: 1 → 100 VUs in 5 seconds
    { duration: '30s', target: 100 }, // Hold the spike for 30 seconds

    // ── Recovery ───────────────────────────────────────────────────────────
    { duration: '5s',  target: 1   }, // Traffic collapses back to 1 VU
    { duration: '10s', target: 1   }, // Recovery window — server should stabilise
  ],

  thresholds: {
    // Up to 10 % request failure tolerated — spikes strain connection pools
    // and thread schedulers.  >10 % suggests the server is overwhelmed and
    // unable to handle burst traffic at all.
    http_req_failed: ['rate<0.10'],

    // 90 % of check assertions must pass.  This ensures correctness is
    // maintained even during the burst phase.
    checks: ['rate>0.90'],
  },
};

// ---------------------------------------------------------------------------
// Per-VU session state (persists across iterations within the same VU)
// ---------------------------------------------------------------------------
let sessionToken = null;

// ---------------------------------------------------------------------------
// Default function
// ---------------------------------------------------------------------------
export default function () {
  // ── One-time per-VU auth setup ───────────────────────────────────────────
  // During the spike phase many VUs start simultaneously, which means many
  // register+login calls happen at the same instant.  This is intentional —
  // it exercises the auth subsystem under concurrent write pressure.
  if (!sessionToken) {
    const email = vuEmail('spike');
    const password = 'Spike_P@ss1';
    const displayName = `Spike VU ${__VU}`;

    try {
      const { token } = registerAndLogin(email, password, displayName);
      sessionToken = token;
    } catch (_) {
      // If auth fails during the spike, skip this iteration gracefully.
      // The failure is already recorded in http_req_failed / checks metrics.
      sleep(1);
      return;
    }
  }

  const headers = authHeaders(sessionToken);

  // ── Spike scenario: lightweight but representative request mix ────────────
  // Keeping the per-iteration work simple so the spike truly tests connection
  // handling capacity rather than individual endpoint performance.

  // 1. Health check — the fastest possible indicator of server liveness
  const healthRes = http.get(`${BASE_URL}/health`, {
    tags: { name: 'health_get' },
  });
  check(healthRes, {
    'spike health: status 200': (r) => r.status === 200,
  });

  // 2. List tasks — typical authenticated read path
  const listRes = http.get(`${BASE_URL}/tasks`, {
    headers,
    tags: { name: 'tasks_list' },
  });
  const listBody = parseJson(listRes);

  check(listRes, {
    'spike tasks list: status 200': (r) => r.status === 200,
    'spike tasks list: has data array': () =>
      listBody !== null && Array.isArray(listBody.data),
  });

  // 3. Create a task — authenticated write path (exercises DB writes at scale)
  const createPayload = JSON.stringify({
    title: `Spike Task VU${__VU} Iter${__ITER}`,
    priority: 'MEDIUM',
    dueDate: futureDateString(5),
  });

  const createRes = http.post(`${BASE_URL}/tasks`, createPayload, {
    headers,
    tags: { name: 'tasks_create' },
  });
  const createBody = parseJson(createRes);

  check(createRes, {
    'spike tasks create: status 201': (r) => r.status === 201,
    'spike tasks create: has id': () =>
      createBody !== null && typeof createBody.id === 'string',
  });

  // 4. Get /users/me — lightweight authenticated read that validates JWT
  //    decoding + DB user lookup is still fast under burst conditions
  const meRes = http.get(`${BASE_URL}/users/me`, {
    headers,
    tags: { name: 'users_get_me' },
  });
  check(meRes, {
    'spike users/me: status 200': (r) => r.status === 200,
  });

  // Minimal think-time — we want the spike to feel like a real burst.
  // 0–0.3 s randomised to avoid thundering-herd synchronisation between VUs.
  sleep(Math.random() * 0.3);
}
