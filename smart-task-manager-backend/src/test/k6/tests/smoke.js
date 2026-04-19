/**
 * smoke.js — Smoke test for the Smart Task Manager API
 *
 * Purpose : Verify that every major API endpoint returns the expected status
 *           code and a structurally valid response body after a fresh deploy or
 *           environment change.
 *
 * Config  : 1 VU, 1 iteration — fast (~5-10 s) and deterministic.
 *
 * Threshold: ALL checks must pass (rate == 1.0).  A single unexpected status
 *            code fails the whole test run so CI/CD pipelines can gate on it.
 *
 * Run     : k6 run src/test/k6/tests/smoke.js
 *           BASE_URL=http://staging:8080 k6 run src/test/k6/tests/smoke.js
 */

import http from 'k6/http';
import { check, group } from 'k6';
import { registerAndLogin } from '../utils/auth.js';
import {
  BASE_URL,
  authHeaders,
  jsonHeaders,
  parseJson,
  uniqueEmail,
  randomColor,
  futureDateString,
} from '../utils/helpers.js';

// ---------------------------------------------------------------------------
// Test configuration
// ---------------------------------------------------------------------------
export const options = {
  vus: 1,
  iterations: 1,

  thresholds: {
    // Every single check must pass — any failure marks the run as failed.
    checks: ['rate==1.0'],

    // Smoke runs against a local / staging server; we expect fast responses.
    http_req_duration: ['p(95)<2000'],

    // Zero tolerance for failed HTTP requests during smoke.
    http_req_failed: ['rate==0.00'],
  },
};

// ---------------------------------------------------------------------------
// Default function — the smoke test scenario
// ---------------------------------------------------------------------------
export default function () {
  // Shared state threaded through the groups below.
  let token = '';
  let categoryId = '';
  let taskId1 = '';
  let taskId2 = '';

  // ══════════════════════════════════════════════════════════════════════════
  // GROUP: Auth
  // ══════════════════════════════════════════════════════════════════════════
  group('auth', () => {
    // Use a randomised suffix so parallel runs and re-runs never collide.
    const email = uniqueEmail('smoke');
    const password = 'Smoke_P@ss1';
    const displayName = 'Smoke Tester';

    const { token: jwt } = registerAndLogin(email, password, displayName);
    token = jwt;

    // Confirm we actually received a non-empty token string.
    check({ token }, {
      'auth: token is a non-empty string': (s) =>
        typeof s.token === 'string' && s.token.length > 10,
    });
  });

  // Abort remaining groups if auth failed — all subsequent requests would 401.
  if (!token) {
    return;
  }

  const headers = authHeaders(token);

  // ══════════════════════════════════════════════════════════════════════════
  // GROUP: Health
  // ══════════════════════════════════════════════════════════════════════════
  group('health', () => {
    const res = http.get(`${BASE_URL}/health`, {
      tags: { name: 'health_get' },
    });
    const body = parseJson(res);

    check(res, {
      'health: status is 200': (r) => r.status === 200,
      'health: body has status field': () => body !== null && typeof body.status === 'string',
      'health: status is UP': () => body !== null && body.status === 'UP',
    });
  });

  // ══════════════════════════════════════════════════════════════════════════
  // GROUP: Users
  // ══════════════════════════════════════════════════════════════════════════
  group('users', () => {
    // GET /users/me — fetch the currently authenticated user
    const getMeRes = http.get(`${BASE_URL}/users/me`, {
      headers,
      tags: { name: 'users_get_me' },
    });
    const getMeBody = parseJson(getMeRes);

    check(getMeRes, {
      'users/me GET: status is 200': (r) => r.status === 200,
      'users/me GET: body has id': () => getMeBody !== null && typeof getMeBody.id === 'string',
      'users/me GET: body has email': () => getMeBody !== null && typeof getMeBody.email === 'string',
      'users/me GET: isActive is true': () => getMeBody !== null && getMeBody.isActive === true,
    });

    // PUT /users/me — update display name
    const updatePayload = JSON.stringify({ displayName: 'Smoke Tester Updated' });
    const putMeRes = http.put(`${BASE_URL}/users/me`, updatePayload, {
      headers,
      tags: { name: 'users_put_me' },
    });
    const putMeBody = parseJson(putMeRes);

    check(putMeRes, {
      'users/me PUT: status is 200': (r) => r.status === 200,
      'users/me PUT: displayName updated': () =>
        putMeBody !== null && putMeBody.displayName === 'Smoke Tester Updated',
    });
  });

  // ══════════════════════════════════════════════════════════════════════════
  // GROUP: Categories
  // ══════════════════════════════════════════════════════════════════════════
  group('categories', () => {
    // POST /categories — create a category
    const createPayload = JSON.stringify({ name: 'Smoke Category', colorHex: randomColor() });
    const createRes = http.post(`${BASE_URL}/categories`, createPayload, {
      headers,
      tags: { name: 'categories_create' },
    });
    const createBody = parseJson(createRes);

    check(createRes, {
      'categories POST: status is 201': (r) => r.status === 201,
      'categories POST: body has id': () => createBody !== null && typeof createBody.id === 'string',
      'categories POST: name matches': () => createBody !== null && createBody.name === 'Smoke Category',
    });

    if (createBody && createBody.id) {
      categoryId = createBody.id;
    }

    // GET /categories — list all categories
    const listRes = http.get(`${BASE_URL}/categories`, {
      headers,
      tags: { name: 'categories_list' },
    });
    const listBody = parseJson(listRes);

    check(listRes, {
      'categories GET: status is 200': (r) => r.status === 200,
      'categories GET: body has data array': () =>
        listBody !== null && Array.isArray(listBody.data),
      'categories GET: total >= 1': () => listBody !== null && listBody.total >= 1,
    });

    // GET /categories/{id} — fetch the newly created category
    if (categoryId) {
      const getRes = http.get(`${BASE_URL}/categories/${categoryId}`, {
        headers,
        tags: { name: 'categories_get_by_id' },
      });
      const getBody = parseJson(getRes);

      check(getRes, {
        'categories GET /{id}: status is 200': (r) => r.status === 200,
        'categories GET /{id}: id matches': () => getBody !== null && getBody.id === categoryId,
      });

      // PUT /categories/{id} — update the category
      const updatePayload = JSON.stringify({ name: 'Smoke Category Updated', colorHex: '#ff0000' });
      const putRes = http.put(`${BASE_URL}/categories/${categoryId}`, updatePayload, {
        headers,
        tags: { name: 'categories_update' },
      });
      const putBody = parseJson(putRes);

      check(putRes, {
        'categories PUT /{id}: status is 200': (r) => r.status === 200,
        'categories PUT /{id}: name updated': () =>
          putBody !== null && putBody.name === 'Smoke Category Updated',
      });
    }
  });

  // ══════════════════════════════════════════════════════════════════════════
  // GROUP: Tasks
  // ══════════════════════════════════════════════════════════════════════════
  group('tasks', () => {
    // POST /tasks — create task 1 (with category and due date)
    const task1Payload = JSON.stringify({
      title: 'Smoke Task 1',
      description: 'Created during smoke test',
      priority: 'HIGH',
      categoryId: categoryId || undefined,
      dueDate: futureDateString(3),
    });
    const create1Res = http.post(`${BASE_URL}/tasks`, task1Payload, {
      headers,
      tags: { name: 'tasks_create' },
    });
    const create1Body = parseJson(create1Res);

    check(create1Res, {
      'tasks POST (with category): status is 201': (r) => r.status === 201,
      'tasks POST (with category): body has id': () =>
        create1Body !== null && typeof create1Body.id === 'string',
      'tasks POST (with category): title matches': () =>
        create1Body !== null && create1Body.title === 'Smoke Task 1',
      'tasks POST (with category): status is TODO': () =>
        create1Body !== null && create1Body.status === 'TODO',
      'tasks POST (with category): priority is HIGH': () =>
        create1Body !== null && create1Body.priority === 'HIGH',
    });

    if (create1Body && create1Body.id) {
      taskId1 = create1Body.id;
    }

    // POST /tasks — create task 2 (no category, different priority)
    const task2Payload = JSON.stringify({
      title: 'Smoke Task 2',
      priority: 'LOW',
    });
    const create2Res = http.post(`${BASE_URL}/tasks`, task2Payload, {
      headers,
      tags: { name: 'tasks_create' },
    });
    const create2Body = parseJson(create2Res);

    check(create2Res, {
      'tasks POST (no category): status is 201': (r) => r.status === 201,
      'tasks POST (no category): body has id': () =>
        create2Body !== null && typeof create2Body.id === 'string',
      'tasks POST (no category): priority is LOW': () =>
        create2Body !== null && create2Body.priority === 'LOW',
    });

    if (create2Body && create2Body.id) {
      taskId2 = create2Body.id;
    }

    // GET /tasks — list tasks, assert count >= 2
    const listRes = http.get(`${BASE_URL}/tasks`, {
      headers,
      tags: { name: 'tasks_list' },
    });
    const listBody = parseJson(listRes);

    check(listRes, {
      'tasks GET list: status is 200': (r) => r.status === 200,
      'tasks GET list: body has data array': () =>
        listBody !== null && Array.isArray(listBody.data),
      'tasks GET list: total >= 2': () => listBody !== null && listBody.total >= 2,
      'tasks GET list: page field present': () =>
        listBody !== null && typeof listBody.page === 'number',
      'tasks GET list: limit field present': () =>
        listBody !== null && typeof listBody.limit === 'number',
    });

    // GET /tasks?status=TODO — filtered list
    const filteredRes = http.get(`${BASE_URL}/tasks?status=TODO`, {
      headers,
      tags: { name: 'tasks_list_filtered' },
    });

    check(filteredRes, {
      'tasks GET list (status=TODO): status is 200': (r) => r.status === 200,
    });

    // GET /tasks/{id} — fetch task by id
    if (taskId1) {
      const getRes = http.get(`${BASE_URL}/tasks/${taskId1}`, {
        headers,
        tags: { name: 'tasks_get_by_id' },
      });
      const getBody = parseJson(getRes);

      check(getRes, {
        'tasks GET /{id}: status is 200': (r) => r.status === 200,
        'tasks GET /{id}: id matches': () => getBody !== null && getBody.id === taskId1,
        'tasks GET /{id}: title matches': () =>
          getBody !== null && getBody.title === 'Smoke Task 1',
      });

      // PUT /tasks/{id} — update task status and title
      const updatePayload = JSON.stringify({
        title: 'Smoke Task 1 Updated',
        status: 'IN_PROGRESS',
        priority: 'MEDIUM',
      });
      const putRes = http.put(`${BASE_URL}/tasks/${taskId1}`, updatePayload, {
        headers,
        tags: { name: 'tasks_update' },
      });
      const putBody = parseJson(putRes);

      check(putRes, {
        'tasks PUT /{id}: status is 200': (r) => r.status === 200,
        'tasks PUT /{id}: title updated': () =>
          putBody !== null && putBody.title === 'Smoke Task 1 Updated',
        'tasks PUT /{id}: status updated to IN_PROGRESS': () =>
          putBody !== null && putBody.status === 'IN_PROGRESS',
      });

      // POST /tasks/{id}/prioritize — enqueue AI prioritisation for a single task
      const prioritizeRes = http.post(
        `${BASE_URL}/tasks/${taskId1}/prioritize`,
        null,
        { headers, tags: { name: 'tasks_prioritize' } }
      );
      const prioritizeBody = parseJson(prioritizeRes);

      check(prioritizeRes, {
        'tasks POST /{id}/prioritize: status is 202': (r) => r.status === 202,
        'tasks POST /{id}/prioritize: body has message': () =>
          prioritizeBody !== null && typeof prioritizeBody.message === 'string',
        'tasks POST /{id}/prioritize: body has taskId': () =>
          prioritizeBody !== null && prioritizeBody.taskId === taskId1,
      });

      // DELETE /tasks/{id} — delete task 1
      const deleteRes = http.del(`${BASE_URL}/tasks/${taskId1}`, null, {
        headers,
        tags: { name: 'tasks_delete' },
      });

      check(deleteRes, {
        'tasks DELETE /{id}: status is 204': (r) => r.status === 204,
      });
    }

    // POST /tasks/prioritize-all — enqueue AI prioritisation for all tasks
    const prioritizeAllRes = http.post(
      `${BASE_URL}/tasks/prioritize-all`,
      null,
      { headers, tags: { name: 'tasks_prioritize_all' } }
    );
    const prioritizeAllBody = parseJson(prioritizeAllRes);

    check(prioritizeAllRes, {
      'tasks POST /prioritize-all: status is 202': (r) => r.status === 202,
      'tasks POST /prioritize-all: body has message': () =>
        prioritizeAllBody !== null && typeof prioritizeAllBody.message === 'string',
      'tasks POST /prioritize-all: body has taskCount': () =>
        prioritizeAllBody !== null && typeof prioritizeAllBody.taskCount === 'number',
    });
  });

  // ══════════════════════════════════════════════════════════════════════════
  // GROUP: Cleanup — delete the category created earlier
  // ══════════════════════════════════════════════════════════════════════════
  group('cleanup', () => {
    if (categoryId) {
      const delCatRes = http.del(`${BASE_URL}/categories/${categoryId}`, null, {
        headers,
        tags: { name: 'categories_delete' },
      });

      check(delCatRes, {
        'categories DELETE /{id}: status is 204': (r) => r.status === 204,
      });
    }

    // DELETE /users/me — clean up the test user account
    const deleteUserRes = http.del(`${BASE_URL}/users/me`, null, {
      headers,
      tags: { name: 'users_delete_me' },
    });

    check(deleteUserRes, {
      'users/me DELETE: status is 204': (r) => r.status === 204,
    });
  });
}
