/**
 * stress.js — Stress test for the Smart Task Manager API
 *
 * Purpose : Push the system beyond its normal operating load to identify the
 *           saturation point, expose resource leaks, and confirm that the
 *           server degrades gracefully rather than crashing.
 *
 * Stages (progressive ramp):
 *   0 → 10  VUs over 30 s  (warm-up)
 *   10 → 30 VUs over 30 s  (moderate load)
 *   30 → 60 VUs over 30 s  (heavy load)
 *   60 → 100 VUs over 30 s (peak stress)
 *   100 VUs  held  for 1 m  (sustained peak — expose degradation)
 *   100 → 0  VUs over 30 s  (cool-down)
 *
 * Thresholds (intentionally softer than load.js — stress tests *may* breach):
 *   p(95) of all request durations < 2 000 ms
 *   Failed HTTP requests            < 5 %
 *   Successful checks               > 95 %
 *
 * How to interpret results:
 *   - If p(95) climbs above 2 s, the server is saturated at that VU count.
 *   - Rising http_req_failed rate indicates connection exhaustion or 5xx errors.
 *   - Check which stage the degradation begins in to size infrastructure correctly.
 *
 * Run: k6 run src/test/k6/tests/stress.js
 *      BASE_URL=http://staging:8080 k6 run src/test/k6/tests/stress.js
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
    { duration: '30s', target: 10  }, // Warm-up: gradual entry
    { duration: '30s', target: 30  }, // Moderate: approaching normal peak
    { duration: '30s', target: 60  }, // Heavy: above normal operating range
    { duration: '30s', target: 100 }, // Peak stress: find the saturation point
    { duration: '1m',  target: 100 }, // Sustain peak: expose degradation / leaks
    { duration: '30s', target: 0   }, // Cool-down: observe recovery behaviour
  ],

  thresholds: {
    // Softer latency gate: acceptable to be slow under extreme load, but not
    // broken.  The 2 s ceiling filters out complete unresponsiveness.
    http_req_duration: ['p(95)<2000'],

    // Up to 5 % failure rate is tolerated — stress tests are *expected* to
    // surface some failures.  A higher rate suggests a hard crash, not just
    // graceful degradation.
    http_req_failed: ['rate<0.05'],

    // 95 % of explicit assertions must still pass even under stress.
    checks: ['rate>0.95'],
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
  if (!sessionToken) {
    const email = vuEmail('stress');
    const password = 'Stress_P@ss1';
    const displayName = `Stress VU ${__VU}`;

    try {
      const { token } = registerAndLogin(email, password, displayName);
      sessionToken = token;
    } catch (_) {
      // If auth itself fails under extreme load, skip this iteration gracefully
      // rather than aborting the entire VU.  The failed checks / requests will
      // already be counted in the thresholds above.
      sleep(2);
      return;
    }
  }

  const headers = authHeaders(sessionToken);

  // ── Heavier iteration scenario ───────────────────────────────────────────
  // Under stress we run a slightly denser request sequence than load.js to
  // generate more server-side work per VU.

  // 1. List tasks (read-heavy path)
  const listRes = http.get(`${BASE_URL}/tasks?limit=20`, {
    headers,
    tags: { name: 'tasks_list' },
  });
  check(listRes, {
    'stress tasks list: status 200': (r) => r.status === 200,
  });

  // 2. List tasks with filter (exercises query-parsing + DB filter)
  const filteredRes = http.get(`${BASE_URL}/tasks?status=TODO&sortBy=PRIORITY&order=desc`, {
    headers,
    tags: { name: 'tasks_list_filtered' },
  });
  check(filteredRes, {
    'stress tasks list filtered: status 200': (r) => r.status === 200,
  });

  // 3. Create a task (write path)
  const taskTitle = `Stress VU${__VU} Iter${__ITER}`;
  const createPayload = JSON.stringify({
    title: taskTitle,
    description: 'Stress test task — safe to ignore',
    priority: ['HIGH', 'MEDIUM', 'LOW'][(__VU + __ITER) % 3],
    dueDate: futureDateString(14),
  });

  const createRes = http.post(`${BASE_URL}/tasks`, createPayload, {
    headers,
    tags: { name: 'tasks_create' },
  });
  const createBody = parseJson(createRes);

  check(createRes, {
    'stress tasks create: status 201': (r) => r.status === 201,
    'stress tasks create: has id': () => createBody !== null && typeof createBody.id === 'string',
  });

  // 4. Immediately fetch the created task (read-after-write consistency check)
  if (createBody && createBody.id) {
    const taskId = createBody.id;

    const getRes = http.get(`${BASE_URL}/tasks/${taskId}`, {
      headers,
      tags: { name: 'tasks_get_by_id' },
    });
    check(getRes, {
      'stress tasks get: status 200': (r) => r.status === 200,
    });

    // 5. Update the task (write path again — exercises optimistic locking / concurrency)
    const updatePayload = JSON.stringify({ status: 'IN_PROGRESS' });
    const updateRes = http.put(`${BASE_URL}/tasks/${taskId}`, updatePayload, {
      headers,
      tags: { name: 'tasks_update' },
    });
    check(updateRes, {
      'stress tasks update: status 200': (r) => r.status === 200,
    });
  }

  // 6. List categories (lightweight read — baseline health indicator)
  const catRes = http.get(`${BASE_URL}/categories`, {
    headers,
    tags: { name: 'categories_list' },
  });
  check(catRes, {
    'stress categories list: status 200': (r) => r.status === 200,
  });

  // Reduced think-time vs load.js — intentionally generates more pressure.
  sleep(0.5 + Math.random() * 0.5); // 0.5–1 s pause
}
