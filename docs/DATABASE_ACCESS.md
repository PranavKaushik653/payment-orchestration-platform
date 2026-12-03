# Accessing the data (for developers)

Tables: `merchants`, `merchant_payment_methods`, `console_users`, `checkout_sessions`, `payments`, `payment_attempts`, `webhook_deliveries`.
Redis holds: `console:session:*` (login sessions), `idempotency:payment:*`, `provider:health:<merchant>:<provider>`, `routing:rule:<merchant>:<method>`, `rl:*` (rate-limit counters).

## Local (Docker Compose)

**Postgres, terminal**
```bash
docker compose exec postgres psql -U app_user -d payment_orchestrator
\dt                      -- list tables
\d payments              -- describe a table
```
**Postgres, GUI** (DBeaver, pgAdmin, or the VS Code "SQLTools"/"PostgreSQL" extensions): host `localhost`, port `5432`, database `payment_orchestrator`, user `app_user`, password `app_secret`.

**Redis**
```bash
docker compose exec redis redis-cli
SCAN 0 MATCH provider:health:* COUNT 100
GET routing:rule:<merchantId>:CARD
TTL console:session:<hash>
```
Use `SCAN`, not `KEYS`, on anything shared.

**Kafka** (when `KAFKA_ENABLED=true`)
```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic payment.events --from-beginning
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic payment.events.dlt --from-beginning
```

## Production (Neon + Upstash)

**Neon**: open the project > **SQL Editor** for quick queries in the browser. For psql or a GUI, use the connection string from **Connect** (direct endpoint, `sslmode=require`):
```bash
psql "postgresql://<user>:<password>@<host>/<database>?sslmode=require"
```
In DBeaver set SSL mode to `require`. Neon's free plan has no IP allow-list, so protect the password and rotate it if shared.

Create a read-only role for day-to-day inspection instead of using the owner role:
```sql
CREATE ROLE dev_readonly LOGIN PASSWORD '<strong password>';
GRANT CONNECT ON DATABASE <database> TO dev_readonly;
GRANT USAGE ON SCHEMA public TO dev_readonly;
GRANT SELECT ON payments, payment_attempts, webhook_deliveries, checkout_sessions, merchants TO dev_readonly;
-- console_users (password hashes) is deliberately not granted
```
Note that `merchants.webhook_secret` is sensitive; avoid screen-sharing that table.

**Upstash**: the database page has a **Data Browser** and a **CLI** tab. From a terminal: `redis-cli --tls -u rediss://default:<password>@<host>:6379`.

## Useful queries
```sql
-- recent payments for one account
SELECT id, status, amount, currency, payment_method, assigned_provider, created_at
FROM payments WHERE merchant_id = 'merch_xxxxxxxxxxxx' ORDER BY created_at DESC LIMIT 20;

-- attempt ledger (shows failover): one row per PSP try
SELECT attempt_number, provider_name, status, latency_ms, error_code, fallback_reason
FROM payment_attempts WHERE payment_id = '<payment uuid>' ORDER BY attempt_number;

-- how often did each PSP win, and how fast
SELECT provider_name, count(*) AS attempts,
       round(avg(latency_ms)) AS avg_ms,
       sum((status = 'SUCCEEDED')::int) AS ok
FROM payment_attempts GROUP BY provider_name;

-- webhook health
SELECT event_type, status, http_status, attempt_count, delivered_at
FROM webhook_deliveries ORDER BY created_at DESC LIMIT 20;

-- accounts and their volume
SELECT m.name, count(p.id) AS payments, coalesce(sum(p.amount), 0) AS total
FROM merchants m LEFT JOIN payments p ON p.merchant_id = m.id GROUP BY m.name ORDER BY payments DESC;
```
