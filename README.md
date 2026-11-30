# Payment Gateway + Aggregator Sandbox

A Spring Boot payment orchestration platform with a React console and hosted checkout.
It simulates multiple PSPs, routes and fails over between them, guarantees idempotent charges, and delivers signed webhooks through Kafka. Everything runs in **sandbox / test mode** with pre-seeded demo data, so there is nothing to configure.

**Stack:** Java 21, Spring Boot 3.5, PostgreSQL 16, Redis 7, Kafka (KRaft), Resilience4j, React 18 + Vite + Tailwind.

## Features

- **Strategy-based routing** per payment method, with priority rules editable at runtime (stored in Redis)
- **Automatic failover** between simulated PSPs (Razorpay-Sim, Cashfree-Sim, Direct-Card-Gateway) using Resilience4j retries and circuit breakers
- **Atomic idempotency**: Redis `SET NX`, so 20 parallel requests with one `Idempotency-Key` produce exactly one charge
- **Two auth realms**: merchant/admin endpoints use `X-API-Key`; customer checkout uses only a scoped `cs_test_...` session token
- **Attempt ledger**: every PSP attempt is stored (provider, latency, error code, fallback reason)
- **Chaos controls**: set any PSP to `HEALTHY`, `DEGRADED_LATENCY` or `DOWN` live
- **Webhooks over Kafka**: HMAC-SHA256 signed, retry + dead-letter topic, manual replay, built-in sandbox receiver. `app.kafka.enabled=false` falls back to in-process delivery
- **Refunds**: full and partial
- **Console UI**: KPIs, PSP health and chaos, routing rules, transaction explorer with attempt trace, webhook feed, hosted checkout

## Quick start

Prerequisites: Java 21, Docker, Node 18+.

### One command (starts everything)

```powershell
.\dev.ps1        # Windows PowerShell
```
```bash
./dev.sh         # Git Bash / macOS / Linux
```

### Or manually, in three terminals

```bash
# 1) infrastructure (Postgres, Redis, Kafka)
docker compose up -d

# 2) backend  -> http://localhost:8080
./mvnw spring-boot:run          # Windows PowerShell: .\mvnw.cmd spring-boot:run

# 3) UI       -> http://localhost:5173
cd ui
npm install
npm run dev
```

Wait for `Started PaymentOrchestrationApplication` in the backend log, then open **http://localhost:5173**.

Run without Kafka: `KAFKA_ENABLED=false ./mvnw spring-boot:run`.
If you ran an older version of this project, reset its schema first: `docker compose down -v`.

### Demo credentials (seeded on startup)

| | |
|---|---|
| Merchant | `merch_demo_01` |
| Secret / admin key | `sk_test_demo_secret` |
| Public key | `pk_test_demo_public` |
| Webhook secret | `whsec_test_demo_secret` |

The UI sends the secret key from `ui/.env.example` (`VITE_MERCHANT_API_KEY`), and the gear icon in the UI changes it at runtime. A key in a browser bundle is fine for a sandbox, but never do this with live keys.

## Using the UI

| Route | What it is |
|---|---|
| `/dashboard` | Merchant and operator console |
| `/checkout` | Hosted customer checkout (auto-creates a demo session) |
| `/checkout/:sessionToken` | Hosted checkout for a specific session |

A good demo flow:

1. **Dashboard**: generate a checkout session, then open the hosted checkout.
2. **Checkout**: pay with the 1-click test credentials below. The customer sees no PSP details.
3. **Dashboard**: click the payment to open the attempt trace. Try a partial refund.
4. **Chaos**: set Direct-Card-Gateway to `DOWN`, pay by card, and watch the failover in the trace.
5. **Webhooks**: watch the signed events arrive and replay one.

## Sandbox test triggers

| Input | Result |
|---|---|
| Card `4111111111111111`, UPI `success@upi` | `SUCCEEDED` |
| Card `4000000000000002`, UPI `fail@upi`, wallet `fail@wallet` | `FAILED` (`INSUFFICIENT_FUNDS`) |
| UPI `pending@upi` | `PROCESSING`, then `SUCCEEDED` after 3-5 s with Kafka event and webhook |
| Amount ending `.99` (e.g. `499.99`) | primary PSP times out and the payment fails over to the fallback |

## API overview

| Realm | Endpoint |
|---|---|
| Merchant (`X-API-Key`) | `POST /api/v1/checkout/sessions` |
| Merchant | `POST /api/v1/payments`, `GET /api/v1/payments`, `GET /api/v1/payments/{id}`, `POST /api/v1/payments/{id}/refund` |
| Customer (token in path) | `GET /api/v1/checkout/sessions/{token}`, `POST .../{token}/pay`, `GET .../{token}/payment` |
| Admin (`X-API-Key`) | `GET /api/v1/admin/providers`, `PATCH .../providers/{provider}/status`, `GET/PUT .../routing-rules[/{method}]` |
| Admin | `GET .../payments/{id}/attempts`, `GET .../webhooks`, `POST .../webhooks/{id}/replay`, `GET .../metrics/summary` |
| Sandbox | `POST/GET /api/v1/sandbox/webhook-sink` |

Swagger UI: http://localhost:8080/swagger-ui/index.html

## Tests

```bash
./mvnw test          # needs Docker (Testcontainers Redis); H2 + embedded Kafka otherwise
cd ui && npm run build   # type-checks and builds the UI
```

Covered: 20-thread idempotency, failover and circuit breaker, session security isolation, Kafka webhook delivery (signature and delivery log), pending UPI, refunds.

## Postman and load tests

- Import `postman/payment-gateway-sandbox.postman_collection.json` and run it with the Collection Runner (top to bottom, about 15 s).
- Load test (needs [k6](https://k6.io)): `k6 run load-tests/payment-burst.js`. Override with `-e BASE_URL=... -e API_KEY=...`.

## Configuration

Everything has a default that matches `docker-compose.yml`. Optional overrides:

| Variable | Default |
|---|---|
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/payment_orchestrator` / `app_user` / `app_secret` |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` |
| `KAFKA_BOOTSTRAP_SERVERS` / `KAFKA_ENABLED` | `localhost:9092` / `true` |
| `VITE_API_BASE_URL` / `VITE_MERCHANT_API_KEY` (in `ui/.env`) | `http://localhost:8080` / `sk_test_demo_secret` |

## Troubleshooting

| Symptom | Fix |
|---|---|
| UI shows "Backend Connection Warning" | Backend isn't up yet, or `VITE_API_BASE_URL` is wrong. Check http://localhost:8080/actuator/health |
| Port 5432 / 6379 already allocated | Stop old containers: `docker rm -f payment-postgres payment-redis` |
| `password authentication failed` | Old Postgres volume: `docker compose down -v` |
| Port 8080 or 5173 in use | Backend: `--server.port=9090`; UI: `npm run dev -- --port 5174`. Update the UI base URL via the gear icon. CORS allows any `localhost` port |
| Webhook feed empty | With Kafka on, delivery is asynchronous. Wait a few seconds, or start with `KAFKA_ENABLED=false` |

## Known limits (sandbox scope)

- Pending UPI resolution is an in-memory timer: a restart during the 3-5 s window leaves that payment `PROCESSING`.
- `webhook_url` is merchant-supplied and called server-side: add an allowlist or private-range block before any public deployment (SSRF).
- API keys are stored in plaintext and the schema uses `ddl-auto: update` (use hashed keys and Flyway for production).
- Idempotency compares keys only, not request bodies.
