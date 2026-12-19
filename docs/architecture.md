# Architecture

Six Spring Boot services, database per service, RabbitMQ choreography. Gateway and Eureka are infrastructure. Delivery and Notification are internal workers.

```
Browser → Gateway :8080 → Auth | Webhook | Event | Analytics
                              ↘ RabbitMQ ↗ Delivery, Notification
```

| Service | Port | Public? | Database | Role |
| --- | --- | --- | --- | --- |
| Gateway | 8080 | yes | none | JWT validate/forward, API-key resolve, rate limit |
| Auth | 8081 | via Gateway | auth_db | Tenants, RS256 JWTs, API keys, `tenant.created` outbox |
| Webhook | 8082 | via Gateway | webhook_db | Endpoints, AES-GCM secrets, subscriptions |
| Event | 8083 | via Gateway | event_db | Publish, match, rematch, replay |
| Delivery | 8084 | no | delivery_db | HTTPS POST to customers, leases, retries |
| Notification | 8085 | no | notification_db | Email on `delivery.exhausted` |
| Analytics | 8086 | via Gateway | analytics_db | Redacted facts and reports |
| Frontend | 5173 | yes | none | React dashboard |

Auth is the only JWT signer. Gateway and public services verify with the public key. Tenant identity is never taken from a spoofable header.

Secrets travel Webhook → `webhook.secrets` → Delivery as AES-GCM ciphertext. Event, Analytics, Notification, and Gateway never bind that exchange.

See [failure-scenarios.md](failure-scenarios.md) for how retries, leases, SSRF blocking, projection versions and replay generations behave under failure, and [api-examples.md](api-examples.md) for request examples.
