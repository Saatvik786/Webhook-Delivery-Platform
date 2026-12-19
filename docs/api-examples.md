# API examples

All public calls go through the Gateway (`http://localhost:8080`). Echo `X-Correlation-Id`.

## Register and login

```bash
curl -s http://localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"tenantName":"Acme","tenantSlug":"acme","email":"ops@acme.test","password":"password1"}'
```

Registration writes `tenant.created` (email, name, slug) to Auth’s outbox. Notification stores that contact.

```bash
curl -s http://localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"tenantSlug":"acme","email":"ops@acme.test","password":"password1"}'
```

Use `Authorization: Bearer <accessToken>` on later calls.

## Endpoint and event

```bash
curl -s http://localhost:8080/api/v1/endpoints \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"url":"https://httpbin.org/post","description":"orders","timeoutMs":5000,"maxRetries":3,"eventTypes":["order.created"]}'
```

The signing secret is returned **once**. Rotate with `POST /api/v1/endpoints/{id}/rotate-secret`.

```bash
curl -s http://localhost:8080/api/v1/events \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"eventType":"order.created","payload":{"orderId":"1"},"source":"demo"}'
```

`GET /api/v1/events/{id}` shows delivery-status projections (no response bodies). Replay: `POST /api/v1/events/{id}/replay`.

## Analytics

```bash
curl -s "http://localhost:8080/api/v1/analytics/overview" -H "Authorization: Bearer $TOKEN"
curl -s "http://localhost:8080/api/v1/analytics/timeseries" -H "Authorization: Bearer $TOKEN"
curl -s "http://localhost:8080/api/v1/analytics/endpoints" -H "Authorization: Bearer $TOKEN"
```

## Workers

There is no `/api/v1/deliveries` or `/api/v1/notifications` route. Health: `/health/auth`, `/health/webhook`, `/health/event`, `/health/analytics`. Mailhog UI: `http://127.0.0.1:8025`. Zipkin: `http://127.0.0.1:9411`.
