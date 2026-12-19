# Failure scenarios

| Failure | What happens |
| --- | --- |
| Stale subscription projection | Version gate ignores older `subscription.*` / `endpoint.*`. Immediate match may miss; one delayed rematch (~2s) catches up. |
| Secret not projected yet | Delivery prepare-retries without burning HTTP attempts (`PROJECTION_NOT_READY`). |
| Customer 5xx / timeout | Attempt FAILED, delivery RETRYING, TTL wakeup 5s→30s→2m→10m→30m. |
| Max attempts or non-retryable | Delivery EXHAUSTED, `delivery.exhausted` → Event, Analytics, Notification. |
| Worker crash mid-POST | STARTED lease expires; sweeper marks FAILED `LEASE_EXPIRED`; retry with same customer idempotency key including `replayGeneration`. |
| Replay while in-flight | Delivery no-ops until SUCCESS/EXHAUSTED; then increments generation and a new retry budget. |
| Poison message (unreadable envelope) | Broker DLQ `delivery.q.poison`. Not the same as exhausted. |
| SSRF URL (localhost, RFC1918, metadata) | Attempt fails `SSRF_BLOCKED`; no customer POST. |
| Duplicate event `Idempotency-Key` | Event returns the original row; no second `delivery.requested`. |
| Duplicate AMQP `messageId` | `processed_messages` / unique constraints make business effect exactly-once. |
| SMTP down | Notification rolls back the log row so Rabbit can requeue (at-least-once email). |
| No tenant contact | Exhausted email skipped `NO_CONTACT` (Auth registration now publishes `tenant.created`). |
| Revoked API key | Auth resolve refuses; Gateway cache expires within ~45s; API-key JWT TTL is 60s. |
| Cross-tenant ID | Repositories always query `tenant_id` from the JWT. Other tenant’s rows 404. |
