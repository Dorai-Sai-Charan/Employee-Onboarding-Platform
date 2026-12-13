# Service Architecture & Run Guide
## Employee Onboarding Platform (EOP)

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-08-18 |
| Status | Draft |
| Related | [TECH_STACK.md](TECH_STACK.md), [DB_ARCHITECTURE.md](DB_ARCHITECTURE.md), [FRD.md](FRD.md) |

---

## 1. Which FRD module goes where

| FRD Module | Service | Why |
|---|---|---|
| FM-01 Role-Based Login | **Java** (issues the JWT) | Java owns `users`/`employees` — it's the source of truth for who can log in. |
| FM-02 Employee Creation & Credential Provisioning | **Java** creates the record → calls **Node** to send the email | Record is relational (Java/MySQL); sending email is Node's job (it owns Nodemailer). |
| FM-03 Profile Completion | **Java** | `employees` table fields, MySQL. |
| FM-04 Task Checklist | **Java** (writes) → calls **Node** to log the audit entry | `tasks` table, MySQL; every status change also produces an audit event. |
| FM-05 Manager Approvals | **Java** (writes) → calls **Node** for audit entry | `approval_items` table, MySQL. |
| FM-06 IT Access Requests | **Java** (writes) → calls **Node** for audit entry | `access_requests` table, MySQL. |
| FM-07 Dashboards | **Java** (all data lives in MySQL) | Percentages computed from Java's own tables. |
| FM-08 Audit Log | **Node** (owns `audit_logs` in MongoDB) | React's "Audit Log" screen calls Node directly for this one view. |
| FM-09 Reminders | **Java decides** (queries MySQL for what's overdue, on a schedule) → **Node sends** (email + logs to `notifications`) | Java owns the business logic ("what's overdue"); Node owns "how to notify." |

**Rule of thumb:** Java owns all business data and decisions. Node is a
"dispatch" service — it only writes audit entries and sends emails when Java
tells it to, and serves the audit log back to the frontend for viewing. Node
never independently decides business logic.

---

## 2. Current architecture: API Gateway + 4 microservices (post microservices-upgrade)

Sections 2–5 below described the *original* 2-service build-out plan and are
kept for history. The platform has since gone through the microservices
upgrade in [`MICROSERVICES_UPGRADE_PLAN.md`](MICROSERVICES_UPGRADE_PLAN.md) —
this is the **current** architecture:

```mermaid
graph LR
    Apache["Apache HTTP Server<br/>(:8000, optional) — static React build"]
    Gateway["API Gateway<br/>(:9000) — JWT auth, routing,<br/>rate limiting, circuit breakers"]
    Eureka["Eureka Server<br/>(:8761) — service registry"]
    Config["Config Server<br/>(:8888) — centralized YAML"]
    Auth["auth-service<br/>(:8081) — MySQL: users, sessions"]
    Emp["employee-service<br/>(:8082) — MySQL: employees"]
    Wf["workflow-service<br/>(:8083) — MySQL: tasks,<br/>approval_items, access_requests"]
    Audit["audit-service (Node)<br/>(:5001) — MongoDB"]
    Kafka["Kafka (:9092)<br/>eop-events + employee-completion-events"]

    Apache -->|"/api/*, /audit-api/*"| Gateway
    Gateway -->|"/api/auth/**, /api/users/**"| Auth
    Gateway -->|"/api/employees/**"| Emp
    Gateway -->|"/api/tasks/**, /api/approvals/**,<br/>/api/access-requests/**, /api/dashboard/**"| Wf
    Gateway -->|"/audit-api/** → /api/**"| Audit
    Auth -. registers .-> Eureka
    Emp -. registers .-> Eureka
    Wf -. registers .-> Eureka
    Audit -. registers .-> Eureka
    Gateway -. discovers via .-> Eureka
    Auth -. fetches config .-> Config
    Emp -. fetches config .-> Config
    Wf -. fetches config .-> Config
    Gateway -. fetches config .-> Config
    Emp -->|Feign: validate manager,<br/>provision new-hire login| Auth
    Wf -->|Feign: employee/manager lookups| Emp
    Wf -->|Feign: IT user lookups| Auth
    Auth -->|AUDIT_LOG, PASSWORD_RESET| Kafka
    Emp -->|AUDIT_LOG, CREDENTIAL_EMAIL| Kafka
    Wf -->|AUDIT_LOG, REMINDER,<br/>EMPLOYEE_COMPLETION_UPDATED| Kafka
    Kafka -->|eop-events| Audit
    Kafka -->|employee-completion-events| Emp
```

**Key differences from the original 2-service design (sections 3-5, kept below for history):**
- The single Java monolith (`server-java`) is gone — split into `auth-service`,
  `employee-service`, `workflow-service`, each owning a subset of the original
  MySQL tables (see [`DB_ARCHITECTURE.md`](DB_ARCHITECTURE.md)) and talking to
  each other over Feign (with Resilience4j timeout/retry/circuit-breaker/
  bulkhead/fallback) instead of in-process method calls.
- `server-node` → renamed `audit-service`; same MongoDB-backed audit/notification
  responsibilities, no new features added in the upgrade beyond Eureka
  registration and trusting the gateway's identity headers.
- React no longer calls the backends directly — everything goes through the
  **API Gateway** (`:9000`), which is the *only* place that validates the JWT;
  downstream services trust `X-User-Id`/`X-User-Role`/`X-User-Email`/
  `X-User-Employee-Id` headers (plus a shared `X-Gateway-Secret`) instead of
  re-parsing tokens.
- Kafka gained a second topic, `employee-completion-events`, purely internal to
  `workflow-service` → `employee-service` (keeps employee status/completion %
  in sync now that the source data moved to a different service — see the
  plan's Implementation Notes for why).
- No UI/component changes — the client already called relative `/api` and
  `/audit-api` paths, so only `client/.env.development` (the dev-server proxy
  target) changed, from `:8080`/`:5001` directly to `:9000` (the gateway).

Full run instructions: [`HOW_TO_RUN.md`](HOW_TO_RUN.md). Full service-by-service
spec, resilience patterns, and every deliberate deviation from the original
plan document: [`MICROSERVICES_UPGRADE_PLAN.md`](MICROSERVICES_UPGRADE_PLAN.md)
(see its "Implementation Notes / Deviations" section at the end).

---

## 3-5. Original 2-service build-out plan (historical — superseded by §2 above)

The sections below describe the *pre-upgrade* plan for going from nothing to a
working 2-service build. They're kept as a historical record of the original
design reasoning; the actual current architecture is §2 above.

### 3.1 How the two pieces connected (original design)

```mermaid
graph LR
    Apache["Apache HTTP Server<br/>(:8000) — static React build + reverse proxy"]
    Java["Java Spring Boot<br/>(:8080) — MySQL"]
    Node["Node.js/Express<br/>(:5001) — MongoDB"]
    Kafka["Kafka<br/>(:9092, topic eop-events)"]

    Apache -->|"/api/*"| Java
    Apache -->|"/audit-api/*"| Node
    Java -->|"publishes AUDIT_LOG /<br/>CREDENTIAL_EMAIL / PASSWORD_RESET / REMINDER"| Kafka
    Kafka -->|consumes| Node
```

- React ↔ Java: plain REST/JSON, JWT in `Authorization: Bearer` header, Java validates via a Spring Security filter.
- React ↔ Node (Audit Log screen only): same JWT/header, Node validated it too, both sides shared one `JWT_SECRET` — this is the piece §2 above changed: only the gateway validates JWTs now.
- Java → Node: async via Kafka (`NodeIntegrationService.java` → topic `eop-events`), never blocking the main MySQL transaction — this pattern is unchanged post-split, just with more publishers (auth/employee/workflow-service each have their own small event producer instead of one shared class).

### 3.2 What needed to change from the very first version of this repo

Very early on, `server-java` was a JDBC console app over SQLite and `server-node`
served its own static HTML/JS frontend — both independent demos that got
restructured into the Spring Boot + MySQL / Express + MongoDB / React split
that then became the pre-upgrade 2-service architecture, and has since become
the 4-microservice architecture in §2.

### 4. How the 2-service version ran locally
Superseded by [`HOW_TO_RUN.md`](HOW_TO_RUN.md), which covers the current
10-piece stack including the one-script orchestrator.
