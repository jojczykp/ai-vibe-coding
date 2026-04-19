/**
 * auth.js — reusable authentication helpers for k6 performance tests.
 *
 * Exports two functions:
 *   - registerAndLogin(email, password, displayName) → { token, email }
 *   - loginOnly(email, password) → token string
 *
 * Both functions call the real HTTP endpoints so they exercise the auth stack
 * as part of test setup rather than bypassing it.
 */

import http from 'k6/http';
import { check, fail } from 'k6';
import { BASE_URL, jsonHeaders, parseJson } from './helpers.js';

/**
 * Registers a brand-new user then immediately logs in to obtain a JWT.
 *
 * @param {string} email       - Unique email address (caller must ensure uniqueness).
 * @param {string} password    - Password that satisfies the API's validation rules.
 * @param {string} displayName - Human-readable name stored on the user record.
 * @returns {{ token: string, email: string }} The JWT and the email that was registered.
 *
 * The function calls `fail()` (aborting the VU iteration) when either the
 * register or the login step returns an unexpected status code, so callers do
 * not need to add extra guards.
 */
export function registerAndLogin(email, password, displayName) {
  // ── Step 1: Register ────────────────────────────────────────────────────
  const registerPayload = JSON.stringify({ email, password, displayName });

  const registerRes = http.post(`${BASE_URL}/auth/register`, registerPayload, {
    headers: jsonHeaders(),
    tags: { name: 'auth_register' },
  });

  const registerOk = check(registerRes, {
    'register: status is 201': (r) => r.status === 201,
    'register: response has id': (r) => {
      const body = parseJson(r);
      return body !== null && typeof body.id === 'string' && body.id.length > 0;
    },
  });

  if (!registerOk) {
    fail(
      `Registration failed for ${email} — status ${registerRes.status}: ${registerRes.body}`
    );
  }

  // ── Step 2: Login ────────────────────────────────────────────────────────
  const token = loginOnly(email, password);

  return { token, email };
}

/**
 * Logs in an already-existing user and returns the JWT token string.
 *
 * @param {string} email    - Email address of an existing user.
 * @param {string} password - Matching password.
 * @returns {string} The raw JWT token value (without "Bearer " prefix).
 *
 * Calls `fail()` when the login response is not 200 or does not contain a
 * `token` field, surfacing the error cleanly in the k6 output.
 */
export function loginOnly(email, password) {
  const loginPayload = JSON.stringify({ email, password });

  const loginRes = http.post(`${BASE_URL}/auth/login`, loginPayload, {
    headers: jsonHeaders(),
    tags: { name: 'auth_login' },
  });

  const loginBody = parseJson(loginRes);

  const loginOk = check(loginRes, {
    'login: status is 200': (r) => r.status === 200,
    'login: response has token': () =>
      loginBody !== null &&
      typeof loginBody.token === 'string' &&
      loginBody.token.length > 0,
    'login: response has expiresAt': () =>
      loginBody !== null && typeof loginBody.expiresAt === 'string',
  });

  if (!loginOk) {
    fail(
      `Login failed for ${email} — status ${loginRes.status}: ${loginRes.body}`
    );
  }

  return loginBody.token;
}
