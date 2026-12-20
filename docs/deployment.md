# Cloud demo deployment (free tier)

> **Status: in preparation, not deployed yet.** This page describes the planned free-tier
> demo environment. It is a personal portfolio/demo environment, **not production**.
> Local Docker Compose (see the root README) is unchanged and remains the reference setup.

## Topology

| Component | Host | Notes |
|---|---|---|
| React dashboard | Vercel (Hobby) | Static Vite build, `frontend/vercel.json` rewrites deep links to `index.html` |
| API Gateway | Render free web service | Only public API entry point. `SPRING_PROFILES_ACTIVE=render` |
| Auth, Webhook, Event, Analytics | Render free web services | Reached by the Gateway over HTTPS |
| Delivery, Notification | Render free web services | RabbitMQ consumers; no API routes. In the `render` profile the Gateway has health-only routes `/health/delivery` and `/health/notification` so the dashboard can wake them |
| PostgreSQL | Neon (free) | One project and branch with six databases, one per service, each owned by its own least-privilege login role (see [PostgreSQL on Neon](#postgresql-on-neon)) |
| RabbitMQ | CloudAMQP Little Lemur (free, shared) | AMQPS (TLS) only |
| Redis | Upstash (free) | TLS (`rediss`) only |
| Eureka | Not deployed | Replaced in the cloud by static service URLs (see below) |
| Zipkin, Mailhog | Not deployed | Tracing is off in the cloud |

Images are built from source with [`docker/Dockerfile.render`](../docker/Dockerfile.render), one Render service per Maven module (`MODULE` build argument).

### Why Eureka is not used in the cloud

Render free web services cannot receive private-network traffic, so the container IPs that services register in Eureka are unreachable from the Gateway. The Gateway keeps its `lb://SERVICE-NAME` routes unchanged and, in the `render` profile ([`application-render.yml`](../infra/api-gateway/src/main/resources/application-render.yml)), resolves them through Spring Cloud's simple discovery client using each service's HTTPS URL. The Gateway's internal API-key resolve client calls `AUTH_SERVICE_URL` directly (`gateway.auth.base-uri`), because simple-discovery instances carry no scheme and an `lb://` base URI would not be rewritten to `https`. All other services run with `EUREKA_CLIENT_ENABLED=false`. Local Compose still uses Eureka.

The `render` profile also limits the public Gateway's actuator to `health` and `info` (the route table at `/actuator/gateway` is not exposed) and allows CORS only from `FRONTEND_ORIGIN`.

This configuration was verified locally: Eureka disabled on every service, the Gateway on the `render` profile with static URLs, images built with `Dockerfile.render` running as a non-root user on Render's `PORT`; registration, login, API-key authentication, endpoint creation, publishing, delivery, retries, exhaustion, replay, analytics and email all passed, CORS rejected other origins and `/actuator/gateway/routes` returned 404.

## Free-tier behaviour

- Render free services **sleep after 15 minutes without inbound HTTP traffic** and take about 3–4 minutes to start at 0.1 CPU (measured locally under 512 MB / 0.1 CPU limits). Delivery and Notification receive no HTTP traffic, so they sleep even while messages are waiting.
- Work is **not lost while services sleep**: events stay in the outbox tables, messages stay in durable RabbitMQ queues, and retry state lives in PostgreSQL. Processing resumes when the service starts.
- All Render free services in the workspace share **750 instance hours per month** (7 services awake all month would need about 5,200), so the demo runs on demand and is never kept awake artificially. Running out suspends every free service in the workspace until the next month.
- **"Start demo backend" screen** (frontend, `VITE_DEMO_WAKE=true`): nothing is woken until a visitor clicks the button, so crawlers and link previews use no hours. It then calls the Gateway's six `/health/*` routes every 5 s until every service answers (any answer also proves the Gateway is up; the Gateway's own actuator endpoints are outside its CORS rules), and opens the dashboard. While the visitor keeps interacting, it repeats those calls every 5 minutes so the RabbitMQ workers don't fall asleep mid-demo; after 30 minutes without interaction it stops, and the services sleep 15 minutes later. One visit costs roughly 2–3.5 instance hours (seven services for the start-up, the visit and the idle period), about 200–350 visits a month.
- Neon's free plan suspends the database compute after 5 minutes without queries (this cannot be turned off) and starts it again on the next connection. The compute is capped at 0.25 CU, so the plan's 100 CU-hours per month cover about 400 active hours; it is only busy while Render services are awake.
- Measured under the limits: peak memory 285–347 MiB per service (512 MiB limit), startup 163–211 s, full workflow (success, retries up to the 10-minute step, exhaustion, replay, analytics, email) passing.

## Security: implemented vs. planned

Application-level security is identical in every environment: Auth-only RS256 signing, JWT verification in the Gateway and services, tenant isolation by `tenant_id`, peppered API-key hashes, AES-256-GCM encrypted endpoint secrets, HMAC-SHA256 payload signatures and SSRF protection in Delivery.

### Gateway-only access

On Render every service has its own public `onrender.com` address, so without a check anyone could call Auth, Webhook, Event or Analytics directly and skip the Gateway's rate limits and header sanitizing. JWT verification and tenant isolation would still apply, but login, register and refresh could be brute-forced without the per-IP limit.

- **Services:** [`GatewayOriginFilter`](../common/common-web/src/main/java/com/webhook/platform/common/web/GatewayOriginFilter.java) runs before Spring Security and rejects, with `403`, any request whose `X-Gateway-Origin` header does not equal `GATEWAY_ORIGIN_SECRET` (constant-time comparison). It is **off unless** `PLATFORM_GATEWAY_ORIGIN_ENABLED=true`, which is set only on the Render services for Auth, Webhook, Event and Analytics. Local Docker Compose does not set it. If it is enabled without a secret, the service refuses to start.
- **Gateway:** the `render` profile adds `SetRequestHeader=X-Gateway-Origin, ${GATEWAY_ORIGIN_SECRET}` as a default filter on every route. `SetRequestHeader` replaces any value a client sends, so a forged header never reaches a service.
- **Exempt paths:** `GET`/`HEAD` on `/actuator/health` and `/actuator/info`, for Render health checks and warm-up. Every service exposes only `health` and `info`, and health details are never shown, so they return only the status (with the names of the liveness and readiness groups) and an empty info object. `/internal/**` is also exempt, because the Gateway calls Auth's `/internal/api-keys/resolve` directly, not through a route; Auth still requires `X-Internal-Gateway-Secret` there, and the other services have no `/internal` endpoints. A path is exempt only when the raw request URI exactly equals its normalized form, so `..`, encoded characters and `;` path parameters never qualify.
- **Separate secrets:** `GATEWAY_ORIGIN_SECRET` (Gateway, Auth, Webhook, Event, Analytics) is independent of `INTERNAL_GATEWAY_SECRET` (Gateway and Auth only), so a service that holds the first cannot call the API-key-to-JWT endpoint. Use a random URL-safe value such as `openssl rand -hex 32`.
- **Delivery and Notification** need no filter: their security rules deny everything except `/actuator/health` and `/actuator/info`.

Limitations: it is a shared secret, not mutual TLS. If it leaked, callers could reach the services directly again, though they would still need a valid JWT for anything beyond register, login, refresh and jwks. Rotation is manual: change the value on all five services and redeploy them together.

Verified locally on the cloud configuration (images built with `Dockerfile.render`, filter enabled on Auth, Webhook, Event and Analytics): direct calls without the header, with a wrong or empty header, and with path tricks were rejected with `403` (or `400` for encoded slashes), including login, register and jwks; the correct header still required a valid JWT; forged headers sent through the Gateway were replaced; health and info returned `200` without details; Auth's internal resolve endpoint still required `X-Internal-Gateway-Secret`; and the full workflow (API keys, delivery, retries, exhaustion, replay, analytics, email) passed through the Gateway.

### Client IP and per-IP rate limiting on Render

Render's documentation says traffic passes through Cloudflare and Render's load balancer, so the app sees the proxy's address, and that the client IP is in `X-Forwarded-For`. It does not say whether a client-supplied `X-Forwarded-For` is replaced or appended to, and Spring's forwarded-header support uses the leftmost (client-controllable) entry. The Gateway therefore keeps using the connection's remote address. On Render this most likely makes all clients share the per-IP limit on register, login and refresh (10 per minute in total), which is a known demo limitation. Trusting a forwarded header needs an observed test on a deployed instance first (send a forged `X-Forwarded-For`, log what arrives, count the hops Render appends).

### PostgreSQL on Neon

One Neon project (free plan, PostgreSQL 18) with a single branch holds six databases. Each is owned by its own login role, and services connect only with that role:

| Database | Owner and login role |
|---|---|
| `auth_db` | `auth_svc` |
| `webhook_db` | `webhook_svc` |
| `event_db` | `event_svc` |
| `delivery_db` | `delivery_svc` |
| `notification_db` | `notification_svc` |
| `analytics_db` | `analytics_svc` |

- **Least privilege:** the roles were created with SQL, so they are not members of `neon_superuser` (roles created in the Neon Console are). They have no SUPERUSER, CREATEDB, CREATEROLE, REPLICATION or BYPASSRLS, are `NOINHERIT`, belong to no other role, and are limited to 10 connections each.
- **Migrations:** each role owns its database, so Flyway can create and change tables in that database's `public` schema (since PostgreSQL 15 only the database owner can). No other service role can.
- **Isolation:** `PUBLIC` access was revoked on every service database; only its owner and the admin role (CONNECT only) can connect. Verified with real logins: each role connects to its own database and is refused (`permission denied for database`) by the others.
- **Admin role:** `neondb_owner`, Neon's default role (a member of `neon_superuser`, which can read and write all data), is used only for administration and never by a service. It holds the ADMIN option on the six roles because it created them.
- **Passwords:** generated by Neon ("Reset password" in the Console). They never appeared in SQL, scripts or this repository and are set only as Render environment variables. Anyone with access to the Neon project can view them there.
- **Connections:** services use the direct (non-pooled) host, because Flyway relies on session-level locks that a transaction-mode pooler does not keep, with TLS and SCRAM channel binding (see Configuration below). `sslmode=verify-full` checks Neon's certificate against the JVM's trusted CAs; confirm it with a connection test before deploying and fall back to `sslmode=require&channelBinding=require` if the certificate chain is not trusted.
- **Exceptions:** Neon's default `neondb` database (left unchanged; `PUBLIC` keeps CONNECT and TEMP) and its `postgres` system database (owned by Neon, cannot be restricted) accept connections from any login role. Service roles cannot create or read tables in either; they can create temporary tables and see role and database names in the system catalogs.
- **Limitations:** all six databases share one compute, capped at 0.25 CU, plus the free plan's 100 CU-hours per month and 1 GB of storage. Local development and tests use PostgreSQL 16.

### RabbitMQ permissions

| | Local Docker Compose (implemented today) | Free cloud demo | Production design (planned, not implemented) |
|---|---|---|---|
| Broker users | One user, `webhook`, tagged `administrator` | One user generated by CloudAMQP | One user per service |
| Permissions | `.*` configure / write / read on vhost `/` for every service | Full rights on the single CloudAMQP vhost for every service | Least privilege per service (below) |
| Transport | Plain AMQP on the Compose network; ports bound to `127.0.0.1` | AMQPS (TLS) | AMQPS (TLS) |
| Management UI | `127.0.0.1:15672` only | CloudAMQP console, behind the CloudAMQP account login; never linked or embedded | Private network only |

**Known limitation of the free demo.** CloudAMQP's free shared plans do not allow creating users, virtual hosts or permissions ("only possible on dedicated plans"), and no free hosted AMQP broker that allows it was found. All services therefore share one credential. A compromised service could publish forged messages (for example delivery jobs or exhausted alerts), consume or purge other services' queues, or read the `webhook.secrets` exchange. Endpoint secrets on that exchange remain AES-256-GCM ciphertext; only Webhook and Delivery hold the key-encryption key, so payload signing secrets are not exposed in plaintext. The credential is stored only in Render environment variables and is never committed.

**Planned production permissions** (per-service broker users):

- `webhook-service` alone may publish `endpoint.secret.projected` to `webhook.secrets`.
- `delivery-service` alone may bind and consume `delivery.q.secrets`.
- Event, Notification, Analytics and the Gateway have no configure, write or read rights on `webhook.secrets`.
- Topic permissions deny publishing `endpoint.secret.projected` on `webhook.topic`.
- Each service may only consume its own queues (`event.q.*`, `delivery.q.*`, `notification.q.*`, `analytics.q.*`).

This needs a broker plan that supports user and permission management (for example a dedicated CloudAMQP plan or a self-managed RabbitMQ).

## Configuration (names only, never values)

Secrets are set in the Render dashboard (or Vercel for the frontend). Nothing below is committed with a value.

| Service | Variables |
|---|---|
| All Render services | `EUREKA_CLIENT_ENABLED=false`, `TRACING_ENABLED=false` |
| Services with a database | `SPRING_DATASOURCE_URL` (`jdbc:postgresql://<neon-direct-host>/<service>_db?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory&channelBinding=require`; the direct host, not the `-pooler` one; the JDBC driver ignores the `channel_binding` spelling), `POSTGRES_USER=<service>_svc` (never `neondb_owner`), `POSTGRES_PASSWORD` (that role's password), `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=3` |
| Services using RabbitMQ | `RABBITMQ_HOST`, `RABBITMQ_PORT=5671`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, `RABBITMQ_VHOST`, `SPRING_RABBITMQ_SSL_ENABLED=true` |
| API Gateway | `SPRING_PROFILES_ACTIVE=render`, `AUTH_SERVICE_URL`, `WEBHOOK_SERVICE_URL`, `EVENT_SERVICE_URL`, `ANALYTICS_SERVICE_URL`, `FRONTEND_ORIGIN`, `REDIS_HOST`, `REDIS_PORT`, `SPRING_DATA_REDIS_USERNAME`, `SPRING_DATA_REDIS_PASSWORD`, `SPRING_DATA_REDIS_SSL_ENABLED=true`, `AUTH_JWT_PUBLIC_KEY`, `API_KEY_PEPPER`, `INTERNAL_GATEWAY_SECRET`, `GATEWAY_ORIGIN_SECRET`, `DELIVERY_SERVICE_URL`, `NOTIFICATION_SERVICE_URL` (health-only wake routes) |
| Auth | `AUTH_JWT_PRIVATE_KEY`, `AUTH_JWT_PUBLIC_KEY`, `API_KEY_PEPPER`, `INTERNAL_GATEWAY_SECRET`, `PLATFORM_GATEWAY_ORIGIN_ENABLED=true`, `GATEWAY_ORIGIN_SECRET` |
| Webhook | `AUTH_JWT_PUBLIC_KEY`, `ENDPOINT_SECRET_KEK`, `PLATFORM_GATEWAY_ORIGIN_ENABLED=true`, `GATEWAY_ORIGIN_SECRET` |
| Event, Analytics | `AUTH_JWT_PUBLIC_KEY`, `PLATFORM_GATEWAY_ORIGIN_ENABLED=true`, `GATEWAY_ORIGIN_SECRET` |
| Delivery | `ENDPOINT_SECRET_KEK`, `DELIVERY_SSRF_ENFORCE=true` |
| Notification | `MAIL_HOST`, `MAIL_PORT=2525` (Render free blocks 25, 465 and 587), `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS=true`, `MAIL_SMTP_STARTTLS_REQUIRED=true`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `NOTIFICATION_MAIL_FROM` (a sender verified in the mail provider). Defaults keep local Mailhog unchanged (no login, no TLS); `MAIL_SMTP_TIMEOUT_MS` (default 10 s) stops a blocked SMTP port from hanging the consumer |
| Vercel (frontend) | `VITE_API_BASE` (the Gateway's HTTPS URL; public by design, not a secret), `VITE_DEMO_WAKE=true` (shows the "Start demo backend" screen; unset locally) |

PEM keys can be pasted into environment variables with real newlines or with `\n` escapes. Alternatively, add them as Render secret files (available at runtime under `/etc/secrets/<filename>`) and set `AUTH_JWT_PRIVATE_KEY_PATH` / `AUTH_JWT_PUBLIC_KEY_PATH`. Render also copies secret files into the build context; `.dockerignore` excludes `*.pem`, `*.key` and `secrets/` so they never enter an image. Render passes service environment variables to the Docker build as build arguments, which is how `MODULE` reaches `Dockerfile.render`; never put secrets in build arguments.

Render settings: Docker runtime, Dockerfile path `docker/Dockerfile.render`, build argument / environment variable `MODULE`, free instance type, auto-deploy off (500 build minutes per month), health check path `/actuator/info` for the Gateway (its `/actuator/health` pings Redis, which would consume the Upstash command quota).
