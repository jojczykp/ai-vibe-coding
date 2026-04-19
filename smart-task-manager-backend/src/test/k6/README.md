# k6 Performance Tests — Smart Task Manager

Performance test suite for the Smart Task Manager backend API, written with
[k6](https://k6.io/).  Tests live alongside the Kotlin unit, integration, and
e2e suites under `src/test/`.

```
src/test/
├── k6/
│   ├── utils/
│   │   ├── auth.js       # Register + login helpers
│   │   └── helpers.js    # Shared constants, header builders, generators
│   └── tests/
│       ├── smoke.js      # 1 VU × 1 iteration — full happy-path validation
│       ├── load.js       # 20 VUs for ~1 m 45 s — realistic concurrent usage
│       ├── stress.js     # 0 → 100 VUs — find the saturation point
│       └── spike.js      # Sudden burst to 100 VUs — recovery verification
└── kotlin/
    ├── unit/
    ├── integration/
    └── e2e/
```

---

## Prerequisites

### macOS (Homebrew)

```bash
brew install k6
```

### Linux (Debian/Ubuntu)

```bash
sudo gpg -k
sudo gpg --no-default-keyring \
  --keyring /usr/share/keyrings/k6-archive-keyring.gpg \
  --keyserver hkp://keyserver.ubuntu.com:80 \
  --recv-keys C5AD17C747E3415A3642D57D77C6C491D6AC1D69
echo "deb [signed-by=/usr/share/keyrings/k6-archive-keyring.gpg] \
  https://dl.k6.io/deb stable main" \
  | sudo tee /etc/apt/sources.list.d/k6.list
sudo apt-get update && sudo apt-get install k6
```

### Docker (no local install required)

```bash
docker pull grafana/k6
# then replace "k6 run ..." with:
docker run --rm -i \
  --network host \
  grafana/k6 run - < src/test/k6/tests/smoke.js
```

> **Minimum version:** k6 ≥ 0.46 (ES-module `import`/`export` syntax is required).

---

## Starting the backend

The tests hit a **running** server.  Start it locally before running any test:

```bash
./gradlew run
# or via Docker Compose (builds the image and starts PostgreSQL + app):
docker compose up --build -d
```

The server binds to `http://localhost:8080` by default.

---

## Running the tests

All commands are run from the **project root**.

### Smoke test (quickest sanity check — ~10 s)

```bash
k6 run src/test/k6/tests/smoke.js
```

Expected output: all checks green, zero failures, exit code 0.

### Load test (~2 min 15 s)

```bash
k6 run src/test/k6/tests/load.js
```

### Stress test (~4 min)

```bash
k6 run src/test/k6/tests/stress.js
```

### Spike test (~1 min)

```bash
k6 run src/test/k6/tests/spike.js
```

---

## Overriding the base URL

Set the `BASE_URL` environment variable to point at any environment:

```bash
# Staging
BASE_URL=http://staging.example.com:8080 k6 run src/test/k6/tests/smoke.js

# CI — Docker network alias
BASE_URL=http://app:8080 k6 run src/test/k6/tests/load.js

# k6 env flag (alternative syntax)
k6 run -e BASE_URL=http://staging.example.com:8080 src/test/k6/tests/smoke.js
```

---

## What each test does

| File | VUs | Duration | Purpose |
|---|---|---|---|
| `smoke.js` | 1 | ~10 s | **End-to-end happy path** — register, create categories & tasks, update, delete, health check.  Every HTTP call has a `check()`. Fail-fast: any check failure fails the run. |
| `load.js` | 0 → 20 → 0 | ~1 m 45 s | **Realistic concurrent usage** — each VU registers once, then loops: list tasks → create → get → update.  Hard thresholds: p(95) < 500 ms, errors < 1 %, checks > 99 %. |
| `stress.js` | 0 → 100 → 0 | ~4 m | **Saturation finder** — progressive ramp to 100 VUs, sustained for 1 min.  Softer thresholds (p(95) < 2 s, errors < 5 %) — this test *is expected* to surface degradation; the goal is to measure *where* it begins. |
| `spike.js` | 1 → 100 → 1 | ~1 m | **Burst recovery** — 1 VU baseline, abrupt spike to 100 VUs for 30 s, then collapse back.  Validates the server does not crash and recovers to baseline latency. Threshold: errors < 10 %. |

---

## Thresholds summary

| Metric | Smoke | Load | Stress | Spike |
|---|---|---|---|---|
| `http_req_duration` p(95) | < 2 000 ms | < 500 ms | < 2 000 ms | — |
| `http_req_duration` p(99) | — | < 1 000 ms | — | — |
| `http_req_failed` | = 0 % | < 1 % | < 5 % | < 10 % |
| `checks` | = 100 % | > 99 % | > 95 % | > 90 % |

A threshold breach causes k6 to exit with a **non-zero exit code**, which fails
CI pipeline steps that gate on the exit code.

---

## Generating HTML reports

k6 can emit structured output consumed by various reporting tools:

```bash
# JSON output for post-processing
k6 run --out json=results.json src/test/k6/tests/load.js

# Stream to InfluxDB + Grafana (if configured)
k6 run --out influxdb=http://localhost:8086/k6 src/test/k6/tests/load.js
```

The official [k6 HTML reporter](https://github.com/benc-uk/k6-reporter) can
turn the JSON output into a human-readable HTML page:

```bash
npm install -g k6-reporter   # one-time
k6 run --out json=results.json src/test/k6/tests/load.js
node -e "const { htmlReport } = require('k6-reporter'); htmlReport('results.json');"
```

---

## Adding new tests

1. Add any new shared utilities to `utils/helpers.js` or `utils/auth.js`.
2. Create a new file under `tests/` following the pattern of the existing files.
3. Always use `__ENV.BASE_URL || 'http://localhost:8080'` (imported from
   `helpers.js`) — never hard-code the host.
4. Use `vuEmail()` / `uniqueEmail()` helpers to avoid email collisions between
   test runs.
5. Tag every `http.*` call with a `tags: { name: '...' }` option so the k6
   summary groups requests meaningfully.
