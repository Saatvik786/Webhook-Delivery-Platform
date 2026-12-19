# Webhook Delivery & Management Platform

A multi-tenant webhook platform built as Spring Boot microservices. Tenants register HTTPS endpoints, subscribe them to event types and publish events; the platform signs each payload, delivers it with retries and leases, alerts the tenant by email when delivery is exhausted, and reports redacted delivery analytics.

**Stack:** Java 25 · Spring Boot 4.1.3 · Spring Cloud 2025.1.5 (Gateway, Eureka) · PostgreSQL 16 · RabbitMQ 3.13 · Redis 7 · Flyway · Testcontainers · React 18 + Vite + TypeScript · Docker Compose · Zipkin · Mailhog

---

## Problem

Sending webhooks reliably is harder than an HTTP POST. A delivery platform has to:

- survive receiver outages and worker crashes without losing or double-sending events,
- prove to receivers that a payload is authentic,
- keep signing secrets out of logs, queues and databases in plaintext,
- refuse to be used as an SSRF proxy into internal networks,
- isolate tenants from each other.

This project implements those concerns with a database-per-service, event-driven architecture.

## Features

- **Tenant onboarding** — registration and login with RS256 JWTs; refresh tokens; per-tenant API keys.
- **Endpoint management** — HTTPS endpoints with per-endpoint timeout and retry budget, event-type subscriptions, secret rotation (secret shown once).
- **Event intake** — publish events with an `Idempotency-Key`; events are matched to subscribed endpoints, with a delayed rematch to absorb projection lag.
- **Signed delivery** — HMAC-SHA256 signature and timestamp headers on every POST.
- **Retries and exhaustion** — database-owned retry state with backoff `5s → 30s → 2m → 10m → 30m`; `EXHAUSTED` status after the budget is spent.
- **Manual replay** — replays start a new *replay generation* with a fresh retry budget.
- **Crash safety** — leased delivery attempts; a sweeper reclaims attempts whose lease expired.
- **Notifications** — email to the tenant contact when a delivery is exhausted (Mailhog locally).
- **Analytics** — counts, time series and per-endpoint latency, built from redacted facts (no payloads, no secrets).
- **Dashboard** — React UI for endpoints, events, delivery history, replay, analytics and API keys.
- **Observability** — correlation IDs, Micrometer tracing to Zipkin, Actuator health checks.

## Architecture

```
Browser / API client
        │
        ▼
  API Gateway :8080  ── JWT validation, API-key exchange, rate limiting (Redis)
        │
        ├── Auth Service        tenants, users, API keys, RS256 JWT signing
        ├── Webhook Service     endpoints, subscriptions, AES-GCM encrypted secrets
        ├── Event Service       event intake, matching, rematch, replay
        └── Analytics Service   redacted delivery facts and reports
                    │
                RabbitMQ (topic exchanges, transactional outbox in every producer)
                    │
        ├── Delivery Service      HTTPS POST to customer URLs, SSRF guard, leases, retries
        └── Notification Service  email on delivery.exhausted

  Eureka (service discovery) · PostgreSQL (one database per service) · Zipkin · Mailhog
```

Delivery and Notification are internal workers with **no Gateway routes**. Services communicate through RabbitMQ events published via a transactional outbox, and consumers deduplicate by message ID, so business effects are exactly-once on top of at-least-once messaging.

### Service responsibilities

| Service | Port | Exposed | Database | Responsibility |
| --- | --- | --- | --- | --- |
| API Gateway | 8080 | yes | — | JWT validation, API-key → JWT exchange, rate limiting, routing |
| Eureka | 8761 | local only | — | Service discovery |
| Auth | 8081 | via Gateway | `auth_db` | Tenants, users, RS256 JWTs, API keys, `tenant.created` events |
| Webhook | 8082 | via Gateway | `webhook_db` | Endpoints, subscriptions, encrypted signing secrets |
| Event | 8083 | via Gateway | `event_db` | Publish, match, rematch, replay, delivery-status projection |
| Delivery | 8084 | no | `delivery_db` | Signed HTTPS delivery, leases, retry scheduling |
| Notification | 8085 | no | `notification_db` | Exhausted-delivery emails |
| Analytics | 8086 | via Gateway | `analytics_db` | Redacted facts, overview, time series, per-endpoint stats |
| Frontend | 5173 | yes | — | React dashboard |

More detail: [docs/architecture.md](docs/architecture.md).

## Security

- **Single JWT signer.** Only Auth holds the RS256 private key and mints tokens (login and API-key exchange). The Gateway and services verify with the public key. Tenant identity always comes from the verified JWT, never from a client header.
- **API keys.** Stored as peppered SHA-256 hashes. The Gateway exchanges a valid key for a short-lived (60 s) JWT and caches the lookup briefly.
- **Encrypted signing secrets.** Endpoint secrets are encrypted with AES-256-GCM under a key-encryption key (KEK). Only ciphertext travels on the `webhook.secrets` exchange, and only Webhook and Delivery bind it. Plaintext exists only in Delivery memory at send time.
- **Payload signatures.** `X-Webhook-Timestamp` and `X-Webhook-Signature: sha256=<hex>` computed over `{timestamp}.{rawBody}`. An idempotency key `{eventId}:{endpointId}:{replayGeneration}` lets receivers deduplicate.
- **SSRF protection.** HTTPS only, no userinfo, no redirects, and DNS resolution checked against loopback, RFC 1918, link-local/metadata, CGNAT and ULA ranges.
- **Tenant isolation.** Every repository query filters by `tenant_id` from the token; other tenants' IDs return 404.
- **Rate limiting.** Redis-backed limits per IP on auth routes and per tenant on API routes.
- **Log hygiene.** No payloads, response bodies or secrets in logs or analytics.

## Delivery and retry workflow

1. A client publishes an event (`POST /api/v1/events`) with an `Idempotency-Key`. A duplicate key returns the original event.
2. Event Service matches the event against its projection of subscriptions and emits `delivery.requested` per endpoint via its outbox.
3. Delivery Service creates a delivery, takes a **lease** on an attempt, decrypts the secret in memory, signs and POSTs the payload.
4. On 2xx the delivery is `SUCCESS`. On 5xx or timeout the attempt is `FAILED`, the delivery becomes `RETRYING`, and a RabbitMQ TTL queue wakes it after the next backoff step.
5. When the retry budget is spent, or the error is non-retryable, the delivery becomes `EXHAUSTED` and `delivery.exhausted` goes to Event, Analytics and Notification.
6. If a worker crashes mid-POST, the lease expires and a sweeper marks the attempt `LEASE_EXPIRED` so it is retried with the same idempotency key.
7. A manual replay increments the replay generation and starts a fresh retry budget.

PostgreSQL owns retry state; TTL queues are only wake-ups. The broker dead-letter queue is reserved for unreadable (poison) messages, which is different from `EXHAUSTED`. See [docs/failure-scenarios.md](docs/failure-scenarios.md) for every failure mode.

## Running locally

### Prerequisites

- Java 25 and Maven 3.9+
- Node.js 18+ and npm
- Docker with Docker Compose
- OpenSSL (or use the PowerShell helper on Windows)

### 1. Environment variables

```bash
cp .env.example .env          # Windows: copy .env.example .env
```

`.env.example` contains only placeholders. Before starting the stack, set at least:

| Variable | Purpose |
| --- | --- |
| `POSTGRES_PASSWORD`, `RABBITMQ_PASSWORD` | Infrastructure credentials (local defaults are `change-me`) |
| `AUTH_JWT_PRIVATE_KEY_PATH`, `AUTH_JWT_PUBLIC_KEY_PATH` | RS256 key files, mounted from `./secrets` |
| `ENDPOINT_SECRET_KEK` | 32-byte key that encrypts endpoint signing secrets |
| `API_KEY_PEPPER` | Pepper for API-key hashes (Gateway and Auth) |
| `INTERNAL_GATEWAY_SECRET` | Shared secret for Gateway → Auth internal calls |

The bundled `rabbitmq/definitions.json` seeds a local `webhook` user whose password is `change-me`; change both together if you change the RabbitMQ password.

### 2. Generate development keys

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out secrets/jwt-private.pem
openssl rsa -in secrets/jwt-private.pem -pubout -out secrets/jwt-public.pem
openssl rand -base64 32       # paste into ENDPOINT_SECRET_KEK
```

On Windows: `powershell -File scripts/generate-dev-keys.ps1`. Everything in `secrets/` is git-ignored.

### 3. Build and start

```bash
mvn -DskipTests package
cd frontend && npm install && npm run build && cd ..
docker compose up --build
```

| URL | What |
| --- | --- |
| http://127.0.0.1:5173 | Dashboard |
| http://localhost:8080 | API Gateway |
| http://127.0.0.1:8025 | Mailhog (emails) |
| http://127.0.0.1:9411 | Zipkin (traces) |
| http://127.0.0.1:15672 | RabbitMQ management |
| 127.0.0.1:15432 | PostgreSQL (host port) |

Health checks:

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/health/auth
curl http://localhost:8080/health/webhook
curl http://localhost:8080/health/event
curl http://localhost:8080/health/analytics
```

For frontend development only: `cd frontend && npm install && npm run dev` (`VITE_API_BASE` defaults to `http://localhost:8080`).

## API

All public calls go through the Gateway. Register, then use the returned access token:

```bash
curl -s http://localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"tenantName":"Acme","tenantSlug":"acme","email":"ops@acme.test","password":"password1"}'

curl -s http://localhost:8080/api/v1/endpoints \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"url":"https://httpbin.org/post","timeoutMs":5000,"maxRetries":3,"eventTypes":["order.created"]}'

curl -s http://localhost:8080/api/v1/events \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"eventType":"order.created","payload":{"orderId":"1"}}'
```

Full examples (login, secret rotation, event detail, replay, analytics): [docs/api-examples.md](docs/api-examples.md).

## Testing

```bash
mvn clean verify                  # unit tests + Testcontainers integration tests (Docker required)
cd frontend && npm run build      # TypeScript type-check and production build
```

Integration tests start PostgreSQL and RabbitMQ with Testcontainers. Tracing is disabled in test profiles.

End-to-end against a running Compose stack (Windows PowerShell):

```powershell
powershell -File scripts/e2e.ps1
```

The script registers a tenant, creates an endpoint pointing at `https://httpbin.org/status/500`, publishes an event, waits for the delivery to exhaust, then checks Analytics and Mailhog, so it exercises retries, notification and analytics without disabling SSRF protection. It needs outbound internet access.

## Demo walkthrough

1. Open the dashboard and register a tenant (Auth publishes `tenant.created`, so Notification knows the contact email).
2. Create an HTTPS endpoint subscribed to `order.created` and copy the signing secret — it is shown once.
3. Publish an `order.created` event and open it to watch delivery status (`SUCCESS`, `RETRYING` or `EXHAUSTED`).
4. Point an endpoint at a URL that returns 500 to see retries, then exhaustion; the alert email appears in Mailhog.
5. Replay the event to start a new generation with a fresh retry budget.
6. Check Analytics for counts and latency, and Zipkin for distributed traces.

## Project structure

```
common/                 shared modules (web conventions, security, AMQP, outbox)
infra/api-gateway       Spring Cloud Gateway
infra/eureka-server     service registry
auth-service  webhook-service  event-service
delivery-service  notification-service  analytics-service
frontend/               React + Vite dashboard
docker/  rabbitmq/      Dockerfiles (local and cloud), Postgres init, broker topology
scripts/                dev key generation, end-to-end script
docs/                   architecture, API examples, failure scenarios, cloud demo deployment
```

## Known limitations

- **Not deployed yet.** The platform runs with Docker Compose. A free-tier cloud demo (Vercel + Render + Neon + CloudAMQP + Upstash) is being prepared; see [docs/deployment.md](docs/deployment.md). There are no Kubernetes manifests or CI pipeline in this repository.
- **Shared broker user.** Compose uses one RabbitMQ user for every service, and the free cloud demo will too (CloudAMQP's free plan cannot create users or permissions). Per-service broker users with least-privilege permissions are the planned production design, documented in [docs/deployment.md](docs/deployment.md#rabbitmq-permissions), and are not implemented.
- **Development secrets.** Keys come from local files or environment variables; there is no secret manager or KEK rotation tooling.
- **SSRF guard blocks local receivers.** Endpoints must be public HTTPS URLs, so testing delivery needs internet access (for example httpbin.org).
- **Browser token storage.** The dashboard keeps tokens in `localStorage`, which is acceptable for a demo but not hardened against XSS.
