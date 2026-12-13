# Employee Onboarding Platform — audit-service

The audit-log + notification microservice: Express 5 + MongoDB, registered
with Eureka as `AUDIT-SERVICE` (`vipAddress: audit-service`) so
`api-gateway`'s `lb://audit-service` route can discover it. It owns the
`audit_logs` and `notifications` collections (see
[`../docs/DB_ARCHITECTURE.md`](../docs/DB_ARCHITECTURE.md)) and never makes
business decisions on its own — it only writes an audit entry or sends an
email when told to via a Kafka event, published today by `auth-service`,
`employee-service`, and `workflow-service` (see
[`../docs/SERVICE_ARCHITECTURE.md`](../docs/SERVICE_ARCHITECTURE.md) and
[`../docs/kafka-apache-setup.md`](../docs/kafka-apache-setup.md)).

This service was renamed from `server-node` as part of the split of the old
monolith into microservices; its Kafka consumer, Mongo models, mailer, and
routes are behaviorally unchanged — only auth and service discovery changed.

## Prerequisites
- Node.js 18+
- A local MongoDB Community Server running (`mongod`) — the `eop_audit`
  database and its collections are created automatically on first write,
  no setup needed.
- A local Kafka broker running (native install, no Docker — see
  [`../docs/kafka-apache-setup.md`](../docs/kafka-apache-setup.md)) with the
  `eop-events` topic created.
- (Optional but expected in the full stack) `eureka-server` running on
  `localhost:8761` for service discovery — this service still starts and
  serves traffic without it, logging a warning instead of crashing.

## Configuration
Copy `.env.example` to `.env` and fill in real values:

| Var | Purpose |
|---|---|
| `GATEWAY_INTERNAL_SECRET` | Must match `api-gateway`'s `gateway.internal-secret` exactly. `api-gateway` is now the only JWT validator in the whole system; it forwards the caller's identity as `X-User-*` headers plus this shared secret, and this service just trusts them (see `src/middleware/gatewayAuth.js`). There is no `JWT_SECRET` here anymore — this service does not parse JWTs at all post-split. |
| `KAFKA_BROKERS` | Must match every Java service's `spring.kafka.bootstrap-servers` — all talk to the same broker. |
| `SMTP_*` | Optional. If `SMTP_HOST` is left blank, emails are logged to the console instead of sent (dev-friendly fallback), so the app runs without real SMTP credentials. |

## Run
```
npm install
npm run dev
```
Starts on `http://localhost:5001`, subscribes a Kafka consumer to the
`eop-events` topic, and attempts Eureka self-registration (non-fatal if
`eureka-server` isn't up yet — the client keeps retrying in the background).

## Auth model
Every request to this service's HTTP routes must come through `api-gateway`.
`src/middleware/gatewayAuth.js` (replacing the old `jwtAuth.js`, which
verified Java-issued JWTs directly) instead:
1. Rejects the request with 401 unless `X-Gateway-Secret` matches
   `GATEWAY_INTERNAL_SECRET`.
2. Reads the caller's identity from `X-User-Id` / `X-User-Email` /
   `X-User-Role` / `X-User-Employee-Id` — headers the gateway set after it
   already validated the real `Authorization: Bearer` JWT — and rejects with
   401 if `X-User-Id` is missing.
3. `requireRole(...)` is unchanged: it still just checks `req.user.role`.

## Routes
Everything `server-java` used to call directly (`/internal/*`) is gone —
those events arrive over Kafka instead (see `src/kafka/eventConsumer.js`).
The only HTTP routes left are the browser-facing reads, reached via the
gateway's `/audit-api/**` → `/api/**` rewrite (so from this service's own
point of view, the paths below are exactly what they were before the split):

| Method | Path | Caller | Purpose |
|---|---|---|---|
| GET | `/api/audit-log` | React (via gateway `/audit-api/audit-log`), HR_ADMIN | audit feed (`?employeeId=`) |
| GET | `/api/notifications` | React (via gateway `/audit-api/notifications`), HR_ADMIN | sent-notification history (`?employeeId=`) |

## Package layout
```
audit-service/
├── server.js                        entry point: connect Mongo, start Kafka consumer, register with Eureka, mount routes, error handler
├── .env.example                      config template
└── src/
    ├── config/
    │   ├── db.js                     mongoose connection
    │   ├── kafka.js                  kafkajs client + consumer factory
    │   ├── mailer.js                 nodemailer transport (falls back to console/dev transport if SMTP not configured)
    │   └── eureka.js                 Eureka client registration (startEureka()/stopEureka()), non-fatal on failure
    ├── kafka/
    │   └── eventConsumer.js          subscribes to "eop-events", dispatches by event type
    ├── models/
    │   ├── auditLog.model.js
    │   └── notification.model.js
    ├── middleware/
    │   ├── gatewayAuth.js            trusts gateway-injected X-User-*/X-Gateway-Secret headers + requireRole() guard
    │   ├── errorHandler.js           AppError subclasses + centralized error → HTTP status mapping
    │   └── requestLogger.js          morgan request logging
    ├── controllers/
    │   ├── auditLog.controller.js    recordAuditLog() (Kafka) + listAuditLog() (REST)
    │   └── notification.controller.js  handleCredentialEmail()/handlePasswordResetEmail()/handleReminder() (Kafka) + listNotifications() (REST)
    └── routes/
        ├── audit.routes.js           mounted at /api/audit-log
        └── notification.routes.js    mounted at /api/notifications
```
