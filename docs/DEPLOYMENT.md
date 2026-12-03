# Deploying for free (production profile)

| Part | Service | Free-tier facts (checked Dec 2026) |
|---|---|---|
| UI | Cloudflare Pages | Unlimited bandwidth, 500 builds/month, commercial use allowed |
| Backend | Render Web Service (Docker) | 750 instance hours/month, 512 MB RAM, sleeps after 15 min idle (about 1 min cold start) |
| Postgres | Neon | 1 GB, no expiry, compute sleeps after 5 min idle, 100 CU-hours/month |
| Redis | Upstash | 256 MB, 500K commands/month, TLS by default |
| Kafka | none (`KAFKA_ENABLED=false`) | Webhooks are delivered in-process; signing, retries-by-replay and the delivery log still work |

Avoid Render's own free Postgres (it expires after 30 days) and Vercel Hobby (non-commercial only).

## How the production profile protects you
`SPRING_PROFILES_ACTIVE=prod` turns on `ProdSafetyCheck`: the app **refuses to start** if demo mode is on, CORS origins are missing or include localhost, webhooks may use http or private addresses, or rate limiting is disabled. It also disables Swagger, exposes only `/actuator/health`, and hides error details. No default credentials exist in this profile: users sign up and get their own private account.

## 1. Postgres (Neon)
Create a project. From **Connect**, choose the **direct** (non-pooled) connection and note host, database, user and password. Build:
- `DB_URL=jdbc:postgresql://<host>/<database>?sslmode=require`
- `DB_USER`, `DB_PASSWORD`

The schema is created on first start (`ddl-auto: update`).

## 2. Redis (Upstash)
Create a database in the region closest to Render. Copy the TLS URL: `SPRING_DATA_REDIS_URL=rediss://default:<password>@<host>:6379`

## 3. Backend (Render)
New > Web Service > your GitHub repo > Language **Docker** > Instance type **Free**. Health Check Path: `/actuator/health/liveness`.

| Key | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `KAFKA_ENABLED` | `false` |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | from step 1 |
| `SPRING_DATA_REDIS_URL` | from step 2 |
| `APP_CORS_ALLOWED_ORIGINS` | your UI origin, e.g. `https://payorchestra.pages.dev` (set after step 4) |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` | `5` |
| `SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE` | `0` |
| `SPRING_DATASOURCE_HIKARI_MAX_LIFETIME` | `240000` |
| `APP_SIGNUP_ENABLED` | `true` (set `false` to close registrations after your demo) |

Render sets `PORT` itself; the app listens on it (`server.port: ${PORT:8085}`).

## 4. UI (Cloudflare Pages)
Workers & Pages > Create > Pages > connect the repo.
- Root directory `ui`, build command `npm install && npm run build`, output directory `dist`
- Variables: `NODE_VERSION=20`, `VITE_API_BASE_URL=https://<your-service>.onrender.com`

`ui/public/_headers` ships a strict Content-Security-Policy. Its `connect-src` allows `https://*.onrender.com`; if your API is on another domain, edit that line.
Then set `APP_CORS_ALLOWED_ORIGINS` on Render to the Pages URL.

## 5. Verify
```bash
curl https://<your-service>.onrender.com/actuator/health/liveness        # {"status":"UP"} (first call may take ~1 min)
curl -i https://<your-service>.onrender.com/api/v1/payments               # 401: nothing is readable without credentials
```
Open the Pages URL, create an account, generate a checkout session, pay with `4111 1111 1111 1111`.

## Free-tier behaviour to expect
- **Cold start:** after 15 idle minutes the first request takes about a minute. A free pinger (cron-job.org) on `/actuator/health/liveness` every 10 minutes keeps it awake; one always-on service fits in the 750 hours. The liveness probe does not touch Postgres, so Neon can still sleep.
- **Redis budget:** each dashboard refresh (every 5 s) costs roughly a dozen Redis commands (session check, chaos and routing reads). A tab left open all day can exhaust 500K/month; use the Live toggle to pause.
- **State lost on sleep:** pending-UPI timers and the in-memory webhook inbox reset on restart. Payments, attempts and delivery logs live in Postgres.

## Remaining gaps before real money (honest list)
Email verification and password reset (needs an email provider), MFA, schema migrations with Flyway (the app uses `ddl-auto: update`), encryption at rest for webhook secrets, audit log, per-tenant quotas, centralised logging and alerting, backups and a restore drill, a WAF, and, for real PSPs, tokenisation and PCI DSS scope reduction (never handle raw card numbers on your own servers).
