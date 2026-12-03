# PayOrchestra: Payment Gateway + Aggregator Sandbox

A multi-tenant payment orchestration platform built with Spring Boot. It simulates several PSPs, routes and fails over between them, guarantees idempotent charges, and delivers signed webhooks through Kafka. Every user gets a private, isolated account.

**Stack:** Java 21, Spring Boot 3.5, PostgreSQL, Redis, Kafka (KRaft), Resilience4j, React 18 + Vite + Tailwind.
Full architecture, flows and design decisions: `docs/PayOrchestra-Architecture.pdf`.

## Features
- **Accounts:** sign-up and login, BCrypt passwords, opaque session tokens in Redis, per-account payment history. Every query is scoped to the signed-in merchant.
- **Three credential types:** console session (`op_...`), merchant API key (`sk_test_...`, stored as a SHA-256 hash and shown once), and a scoped, expiring customer checkout token (`cs_test_...`).
- **Routing and failover:** strategy-based routing per payment method (Razorpay-Sim, Cashfree-Sim, Direct-Card-Gateway), Resilience4j retries and circuit breakers per tenant and PSP, and an attempt ledger.
- **Atomic idempotency:** Redis `SET NX`, so 20 parallel requests with one key produce exactly one charge.
- **Webhooks:** HMAC-SHA256 signed, Kafka retry and dead-letter topic, replay, in-process fallback when Kafka is off, SSRF-protected targets.
- **Sandbox chaos:** per-account PSP `HEALTHY` / `DEGRADED_LATENCY` / `DOWN` and editable routing chains.
- **Hardening:** rate limiting, security headers, test-card-only guard, fail-fast production profile, CI with CodeQL and dependency audit.

## Quick start (local)
Prerequisites: Java 21, Docker, Node 18+.

```powershell
.\dev.ps1        # Windows PowerShell: infra + backend (demo profile) + UI
```
```bash
./dev.sh         # Git Bash / macOS / Linux
```
Or manually:
```bash
docker compose up -d --wait
SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run     # PowerShell: $env:SPRING_PROFILES_ACTIVE='demo'; .\mvnw.cmd spring-boot:run
cd ui && npm install && npm run dev
```
Backend: http://localhost:8085  UI: http://localhost:5173

The **demo profile** is for local development only: it seeds the account `demo` / `demo-pass-1234` and the API key `sk_test_demo_secret`, and relaxes rate limits. You can also just click **Create account**. Without the profile (and in production) nothing is seeded.
If you ran an older version, reset the schema first: `docker compose down -v`.

## Sandbox test triggers
| Input | Result |
|---|---|
| Card `4111 1111 1111 1111` (also `4242...`, `5555 5555 5555 4444`), UPI `success@upi` | `SUCCEEDED` |
| Card `4000 0000 0000 0002`, UPI `fail@upi`, wallet `fail@wallet` | `FAILED` (`INSUFFICIENT_FUNDS`) |
| UPI `pending@upi` | `PROCESSING`, then `SUCCEEDED` after 3-5 s with Kafka event and webhook |
| Amount ending `.99` (e.g. `499.99`) | primary PSP times out, automatic failover |
| Any other card number | rejected: the sandbox only accepts test cards |

## API overview
| Realm | Endpoints |
|---|---|
| Public | `POST /api/v1/auth/signup`, `POST /api/v1/auth/login` |
| Console token or API key | `POST/GET /api/v1/payments`, `POST /api/v1/payments/{id}/refund`, `POST /api/v1/checkout/sessions`, `GET /api/v1/auth/me`, `POST /api/v1/auth/logout` |
| Console (scoped to your account) | `/api/v1/console/providers`, `.../providers/{p}/status`, `.../routing-rules[/{method}]`, `.../payments/{id}/attempts`, `.../webhooks[/{id}/replay]`, `.../metrics/summary`, `.../account`, `.../account/webhook-url`, `.../account/api-key/rotate` |
| Customer (token in path) | `GET /api/v1/checkout/sessions/{token}`, `POST .../{token}/pay`, `GET .../{token}/payment` |

Swagger UI (local only): http://localhost:8085/swagger-ui/index.html

## Tests
```bash
./mvnw test          # Docker required (Testcontainers Redis); H2 and embedded Kafka otherwise
cd ui && npm run build
```
Covers 20-thread idempotency, failover and circuit breaker, Cashfree as final CARD fallback, session isolation, **sign-up/login/logout, API key rotation and tenant isolation (user B cannot see, refund, trace or replay user A's data)**, SSRF validation, rate limiting, security headers, Kafka webhook delivery, pending UPI and refunds.

Other tools: `postman/payment-gateway-sandbox.postman_collection.json` (Collection Runner, top to bottom) and `k6 run load-tests/payment-burst.js` (run against the demo profile).

## Deploy and operate
- Free deployment (Render + Neon + Upstash + Cloudflare Pages): `docs/DEPLOYMENT.md`
- Reading the database, Redis and Kafka: `docs/DATABASE_ACCESS.md`

## Known limits
No email verification or password reset yet, no MFA, schema managed by `ddl-auto: update` (use Flyway for production), webhook secrets stored unencrypted, pending-UPI resolution is an in-memory timer, and PSPs are simulated (real PSPs need tokenisation and PCI scope reduction).
