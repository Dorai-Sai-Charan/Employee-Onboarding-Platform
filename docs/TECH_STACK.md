# Tech Stack
## Employee Onboarding Platform (EOP)

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-08-17 |
| Status | Draft |
| Related | [BRD.md](BRD.md), [SRS.md](SRS.md), [FRD.md](FRD.md) |

Sources: your stated stack (React, Java Spring Boot + Node.js split, MySQL + MongoDB),
cross-checked against actual working code in
`C:\Users\dorai\OneDrive\Documents\Publicis_Sapient\sapient-blr-batch`
(primarily `02-tech/mts-production/*`, `02-tech/stlc-demo/`, and the MERN/assessment
demos). Every choice below is either something you specified or something with a
concrete, working precedent in that repo — nothing here is generic best-practice
padding. Where the training repo had **no** working example (only slide/markdown
prose), it's called out explicitly so you know it's a gap you're filling, not a
pattern you're reusing.

---

## 1. Service Split (the key architectural decision)

The training repo's `mts-production` project already builds almost exactly what
you asked for: a Java Spring Boot backend for the core transactional domain,
calling a separate Node.js service for a side-concern, wrapped in try/catch so a
down side-service never blocks the main flow (`mts-backend/README.md`). Map that
directly onto EOP:

| Service | Owns | Why |
|---|---|---|
| **Java Spring Boot + MySQL** | Employee, User/Account, Task, ApprovalItem, AccessRequest | Relational, FK-heavy (employee→manager, task→employee), needs referential integrity — matches `mts-backend` (Spring Data JPA/Hibernate over MySQL). |
| **Node.js/Express + MongoDB** | Audit Log + Notifications/Reminders | Append-only, schema-light, high-write, no relational integrity needed — matches `mts-notification-service` exactly (Java calls Node via REST, non-blocking). |

The Java service is the "core" — it owns auth/records/tasks/approvals/access and
is the source of truth. The Node service is a **downstream consumer**: Java posts
an event (e.g. "task completed," "employee created") to it; it writes an audit
entry and/or sends the relevant email. React talks to the Java service directly
for all normal screens, and only indirectly touches the Node service (e.g. an
HR "Audit Log" screen could either call Node directly or be proxied through Java
— pick one consistently; direct is simpler).

---

## 2. Frontend

| Piece | Choice | Evidence |
|---|---|---|
| Framework | React 18/19 | You specified it; both versions appear in the repo (`mts-frontend`: 18.3.1, newer demos: 19.2.8) — use latest 19.x for a new project. |
| Build tool | Vite | Used in every React demo in the repo, no CRA/webpack anywhere. |
| Routing | react-router-dom v7 | Consistent across all repo demos. |
| CSS | Bootstrap 5.3.x | Used in `03-play-with-css-frameworks` and as an npm dep in React demos — fine for a simple, non-designer-heavy internal tool. Plain CSS/HTML also acceptable per your original ask; Bootstrap just saves time on forms/tables/dashboards, which is most of this app. |
| Linting | ESLint (flat config) + `eslint-plugin-react-hooks` + `eslint-plugin-react-refresh` | Exact setup found in `01-react-demo1/eslint.config.js` and the MERN frontend. |
| Formatting | *(gap — not in repo)* Prettier, optional | No Prettier config anywhere in the training repo. Add it only if inconsistent formatting actually becomes annoying; not load-bearing. |

---

## 3. Backend — Java / Spring Boot

| Piece | Choice | Evidence |
|---|---|---|
| Version | Spring Boot 3.3.x, Java 17, Maven | `mts-backend/pom.xml` pattern. |
| Web | spring-boot-starter-web | Standard REST controllers. |
| Data | spring-boot-starter-data-jpa + Hibernate | `mts-backend` pattern. |
| Validation | spring-boot-starter-validation | `mts-backend` pattern — validate incoming DTOs (email format, required fields). |
| DB driver | `com.mysql:mysql-connector-j` (prod), H2 (local/dev default) | `mts-backend` profile pattern below. |
| Boilerplate | Lombok | `mts-backend` pattern. |
| **Auth — gap, needs adding** | Spring Security + JWT (`spring-boot-starter-security` + a JWT lib e.g. `jjwt`) | The training repo has **no Spring Security example at all** — the only JWT pattern found is on the Node/MERN side (`jsonwebtoken` + `bcrypt`, in `authMiddleware.js`). Since Java is your source of truth for login (FM-01/FM-02), implement JWT issuance there: hash passwords with BCrypt, issue a JWT on login, validate it on every endpoint via a filter. Share the JWT signing secret with the Node service so it can validate the same tokens without its own login flow. |
| **API docs — gap, needs adding** | springdoc-openapi | Training repo has Swagger only on the Node/MERN side (`swagger-jsdoc`+`swagger-ui-express`), nothing on Java. Add `springdoc-openapi-starter-webmvc-ui` for a `/swagger-ui.html` equivalent. |

**Environment/profile pattern (copy this directly — it's clean):**
`application.yml` (default/dev, H2) → `application-test.yml` (H2, no seed data) →
`application-prod.yml` (real MySQL). Schema is managed by a hand-written
`schema.sql` with `ddl-auto: validate` in prod (Hibernate checks the schema
matches entities but never auto-generates it) — exactly the `mts-production`
pattern. No Flyway/Liquibase in the training repo; for a project this size,
a single `schema.sql` is enough — skip a migration tool.

---

## 4. Backend — Node.js (Audit + Notifications service)

| Piece | Choice | Evidence |
|---|---|---|
| Framework | Express 5.x | `mts-notification-service` uses 4.19, newer demos use 5.x — use 5.x for a new build. |
| MongoDB access | Mongoose | Repo has two competing patterns (raw `mongodb` driver vs. Mongoose); Mongoose is the better fit here since AuditLogEntry has a known shape you want validated (timestamp, actor, action, role) — matches `assessment-04`'s Mongoose usage. |
| Dev reload | `node --watch` or `nodemon` | Both appear in repo; either is fine. |
| **Email delivery — gap, needs adding** | Nodemailer (SMTP) | The training repo has **no real email-sending code anywhere** — `mts-notification-service` only logs notifications to an in-memory dashboard, it never actually sends anything. Since FM-02 (credential email) and FM-09 (reminders) are real requirements for you, add Nodemailer here — it's the natural place since this service already owns "notifications." |
| Auth (as a downstream service) | Validate the same JWT Java issues (`jsonwebtoken` verify, shared secret) | Don't build a second login flow — this service should only trust requests carrying a valid JWT from the Java service or an authenticated HR/Admin browser session. |
| No TypeScript | Plain CommonJS | Every Node example in the repo is CommonJS — matches your "keep it simple" direction; don't add TS unless you specifically want it. |

---

## 5. Databases

| DB | Used for | Tooling |
|---|---|---|
| MySQL | Employee, User, Task, ApprovalItem, AccessRequest | Hand-written `schema.sql` (FKs, CHECK constraints, indexes) — pattern from `mts-production/database/schema.sql`. |
| MongoDB | AuditLogEntry, Notification/Reminder records | Mongoose schemas in the Node service. |

This is the same "service owns its database, matched to its tech stack" pattern
the repo's `FoodExpress/architecture.md` documents (Node services → MongoDB,
Java service → MySQL) — you're not inventing a new pattern, you're following one
already validated in the training material.

---

## 6. Testing

| Layer | Choice | Evidence |
|---|---|---|
| Java unit/integration | JUnit 5 + Mockito + Spring Boot Test | `mts-backend` and `assessment-05` (QuickTicket) both use this exact combo. |
| Java test organization | Keep it to **unit** + **integration** packages only | `mts-backend` has a much larger taxonomy (unit/integration/system/smoke/sanity/regression/uat/nonfunctional) — that's more ceremony than a simple v1 needs. Borrow the *pattern* (package-by-test-type) but only take two categories. |
| Node unit/API | Jest + Supertest | `mts-notification-service` pattern exactly. |
| React component tests | Jest + `@testing-library/react` + `@testing-library/jest-dom` | `mts-frontend` pattern exactly. |
| E2E | Playwright | Only E2E tool with a working example in the repo (`stlc-demo/playwright.config.js` + `tests/e2e/`). No Cypress/Selenium code found despite being name-dropped in slides — don't add them. |
| API/manual testing | Postman collection (+ Newman if you want it automated) | `assessment-05`'s `QuickTicket-API-Tests.postman_collection.json` is a real, working example of this. |
| Load/performance testing | **Skip.** | Repo has no real load-testing tool (JMeter/k6/Gatling only named in slides, never used). Given your "keep it simple" direction and this being an internal tool, this isn't worth adding for v1. |

---

## 7. What to deliberately skip (per your "keep it simple" direction, and because the training repo doesn't actually use them either — only mentions them in slides)

- Docker/Kubernetes, Terraform, Jenkins/GitHub Actions pipelines, Grafana/Loki/Jaeger — none of this exists as working config anywhere in the training repo either (`Module-14-Infrastructure` is markdown/slide prose only). Run everything locally (Java on one port, Node on another, React dev server, local MySQL + MongoDB) until there's an actual deployment need.
- Kafka/RabbitMQ — no message broker anywhere in the repo; plain REST calls between the two services (as `mts-production` does) is enough at this scale.
- Flyway/Liquibase — a single `schema.sql`, applied manually, is what the repo actually does.
- Checkstyle/PMD/SpotBugs, Prettier — not used anywhere in the repo; add only if they start solving a real pain point.

---

## 8. Summary — full stack at a glance

- **Frontend:** React 19 + Vite + react-router-dom v7 + Bootstrap 5 + ESLint
- **Core backend:** Java 17 + Spring Boot 3.3 + Spring Data JPA + Spring Security (JWT) + springdoc-openapi, over **MySQL**
- **Audit/Notification backend:** Node.js + Express 5 + Mongoose + Nodemailer, over **MongoDB**
- **Testing:** JUnit 5 + Mockito (Java) · Jest + Supertest (Node) · Jest + React Testing Library (frontend) · Playwright (E2E) · Postman (API)
- **Everything else (Docker, CI/CD, message brokers, migration tools):** deferred — not needed at this stage, and not proven anywhere in the training repo either

---

## 9. Microservices upgrade additions

Added when the Java monolith was split into `auth-service`/`employee-service`/
`workflow-service` behind a Gateway, per
[`MICROSERVICES_UPGRADE_PLAN.md`](MICROSERVICES_UPGRADE_PLAN.md) — none of
this was in the original 2-service design in §1-8 above:

| Piece | Choice | Where used |
|---|---|---|
| Service discovery | Spring Cloud Netflix Eureka (`spring-cloud-starter-netflix-eureka-server`/`-client`) | `eureka-server` (registry); every Java service + `audit-service` (via `eureka-js-client` from Node) register with it; `api-gateway` discovers targets via `lb://` URIs instead of hardcoded hosts/ports. |
| Centralized config | Spring Cloud Config Server, **native** (classpath/file) backend, not a separate Git repo | `config-server`, serving `config-server/src/main/resources/config-repo/*.yml` to every Java service via `spring.config.import: optional:configserver:...` (the `optional:` prefix means a service still starts from its own local `application.yml` if config-server is down). |
| API Gateway | Spring Cloud Gateway (WebFlux/reactive) | `api-gateway` — single entry point, JWT validation (once, for the whole system), identity-header propagation, path/method-based routing, CORS. |
| Rate limiting | Bucket4j (`com.bucket4j:bucket4j-core`), in-memory bucket cache | `api-gateway`, per-user-per-endpoint. |
| Resilience patterns | Resilience4j (`resilience4j-spring-boot3`) — timeout, retry, circuit breaker, bulkhead, fallback | `api-gateway` (per-route circuit breakers) and every Java service's Feign clients (cross-service calls) and select internal operations (login, bulk-import, approval processing) — see the plan's Part 5/§5 for the exact per-service table. |
| Service-to-service calls | Spring Cloud OpenFeign + Spring Cloud LoadBalancer (`lb://` + Eureka) | `employee-service` → `auth-service`; `workflow-service` → `employee-service` + `auth-service`. Never a direct cross-schema JPA relationship, even though all 3 still share one MySQL instance — see [`DB_ARCHITECTURE.md`](DB_ARCHITECTURE.md) §1.1. |
| Identity propagation | Custom header contract (`X-User-Id`/`-Role`/`-Email`/`-Employee-Id` + `X-Gateway-Secret`) | The gateway validates the JWT once and injects these headers; every downstream service (Java and Node) trusts them instead of re-parsing a JWT, gated on the shared `X-Gateway-Secret` so a request that bypasses the gateway can't forge identity. |
| Event streaming (expanded) | Kafka, unchanged library (`spring-kafka`/`kafkajs`), one new topic | `eop-events` (unchanged, audit/notification events) plus new `employee-completion-events` (internal, `workflow-service` → `employee-service` only, keeps cached completion-percentage columns in sync post-split). |

**Deliberately NOT added** (see the plan's Implementation Notes for full
reasoning): a real Git-backed config repo (native backend used instead); a
shared parent Maven POM (each service builds standalone, matching the
pre-split convention); Docker/Kubernetes for any of this (still native
per-machine processes, consistent with §7's original "keep it simple"
direction).
