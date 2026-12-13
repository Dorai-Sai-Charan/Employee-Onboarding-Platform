# Database Architecture
## Employee Onboarding Platform (EOP)

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-08-18 |
| Status | Draft — for presentation |
| Related | [TECH_STACK.md](TECH_STACK.md), [SRS.md](SRS.md), [FRD.md](FRD.md) |

---

## 1. Why two databases (polyglot persistence)

| DB | Owns | Reason |
|---|---|---|
| **MySQL** | Users, Employees, Tasks, Approval Items, Access Requests | This is the *core onboarding domain* — every record has strict relationships (an employee has one manager, a task belongs to one employee, an approval belongs to one manager+employee) that need foreign keys and referential integrity. Relational is the right fit. |
| **MongoDB** | Audit Log, Notifications | These are *append-only event streams*, not related records — an audit entry is just "who did what, when," written once and never updated, at high frequency, with a shape that can vary by action type. A schema-flexible document store fits better than forcing every possible action into a rigid relational table. |

This mirrors a real pattern (Java service → MySQL for core domain, separate Node
service → MongoDB for a downstream/side-concern like notifications) rather than
splitting the databases arbitrarily.

---

## 2. MySQL — Core Domain Schema

```mermaid
erDiagram
    USERS ||--o| EMPLOYEES : "logs in as"
    USERS ||--o{ EMPLOYEES : "manages"
    EMPLOYEES ||--o{ TASKS : "has"
    EMPLOYEES ||--o{ APPROVAL_ITEMS : "has"
    EMPLOYEES ||--o{ ACCESS_REQUESTS : "has"
    USERS ||--o{ APPROVAL_ITEMS : "decides"
    USERS ||--o{ ACCESS_REQUESTS : "grants"

    USERS {
        bigint user_id PK
        varchar email UK
        varchar password_hash
        enum role "HR_ADMIN, NEW_HIRE, MANAGER, IT"
        datetime created_at
    }
    EMPLOYEES {
        bigint employee_id PK
        bigint user_id FK "login account, role=NEW_HIRE"
        varchar full_name
        varchar department
        bigint manager_user_id FK "must be role=MANAGER"
        enum status "NOT_STARTED, IN_PROGRESS, COMPLETED"
        int profile_completion_pct
        datetime created_at
    }
    TASKS {
        bigint task_id PK
        bigint employee_id FK
        varchar task_name
        enum owner_role "HR_ADMIN, NEW_HIRE"
        enum status "PENDING, IN_PROGRESS, COMPLETED"
        datetime due_date
        datetime completed_date
    }
    APPROVAL_ITEMS {
        bigint approval_id PK
        bigint employee_id FK
        bigint manager_user_id FK
        varchar title
        enum status "PENDING, APPROVED, REJECTED"
        varchar comment
        datetime decided_date
    }
    ACCESS_REQUESTS {
        bigint access_id PK
        bigint employee_id FK
        varchar item_name "e.g. Laptop, Email Account, VPN"
        enum status "PENDING, GRANTED"
        bigint granted_by_user_id FK
        datetime granted_date
    }
```

### Table notes
- `users` holds every login account across all 4 roles — one table, `role` column
  discriminates. `employees.user_id` links a NEW_HIRE user to their employee record.
- `employees.manager_user_id` enforces "every employee has exactly one manager"
  (BR from BRD) via a FK constraint into `users` (only valid where that user's
  `role = 'MANAGER'` — enforced in application code, since MySQL FKs can't
  conditionally check another column).
- `tasks.owner_role` is what makes the single shared checklist work for both
  HR-owned and New-Hire-owned tasks (see FRD FM-04) without separate tables.
- Percentages (`profile_completion_pct`, task/approval/access %) were
  **computed on read** in the original single-Java-service design, not stored
  redundantly. **Post microservices-split, this changed** — see §1.1 below.

### 1.1 Post-split additions (microservices upgrade)

Two additions were needed to support splitting the Java monolith into
`auth-service` / `employee-service` / `workflow-service` without losing any
existing behavior — see
[`MICROSERVICES_UPGRADE_PLAN.md`](MICROSERVICES_UPGRADE_PLAN.md)'s
"Implementation Notes" for the full rationale. **The shared-MySQL decision
itself did not change** — 3 Java services now each own a subset of these same
tables (`auth-service` → `users` + `sessions`; `employee-service` →
`employees`; `workflow-service` → `tasks`/`approval_items`/`access_requests`),
still in one `eop_core` schema, still with real FK constraints — the plan's
Part 6 rationale (referential integrity, no distributed transactions needed at
this scale) held up.

1. **`employees` gained 3 cached columns**: `task_completion_pct`,
   `approval_completion_pct`, `access_completion_pct` (INT, default 100).
   Before the split, the single Java service computed these live by joining
   `employees` against `tasks`/`approval_items`/`access_requests` on every
   read. After the split, `employee-service` no longer has those tables —
   `workflow-service` does. Rather than a synchronous cross-service call on
   every `GET /api/employees/*`, `workflow-service` recomputes all 3
   percentages (same formulas as before: empty category ⇒ 100%, else % of
   items in a terminal state) after every task-status-change / approval-decision
   / access-grant, and publishes them on a dedicated Kafka topic
   (`employee-completion-events`); `employee-service` consumes that, updates
   these 3 columns, and reruns the same `status` recompute formula as before
   (COMPLETED iff all 4 percentages — these 3 plus `profile_completion_pct` —
   are 100; IN_PROGRESS iff any real progress exists; else NOT_STARTED).
   Trade-off: eventual rather than synchronous consistency — acceptable here
   since status/completion % is informational display data, not something
   gating a transaction.

2. **New `sessions` table**, owned exclusively by `auth-service` — backs the
   new session-management/refresh-token feature (`POST /api/auth/refresh`,
   `/validate`, `/logout`):
   ```sql
   CREATE TABLE IF NOT EXISTS sessions (
       session_id          BIGINT AUTO_INCREMENT PRIMARY KEY,
       user_id             BIGINT       NOT NULL,
       refresh_token_hash  VARCHAR(255) NOT NULL UNIQUE,
       issued_at           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
       expires_at          DATETIME     NOT NULL,
       revoked             BOOLEAN      NOT NULL DEFAULT FALSE,
       CONSTRAINT fk_sessions_user FOREIGN KEY (user_id) REFERENCES users (user_id)
   );
   CREATE INDEX idx_sessions_user ON sessions (user_id);
   ```
   Refresh tokens are stored hashed, never in plaintext; a session is revoked
   (not deleted) on logout/rotation, preserving an audit trail of past sessions.

**Cross-service data access rule**: each service's JPA entities map ONLY to the
table(s) it owns. Where one service needs another's data (e.g.
`employee-service` validating a manager's role, `workflow-service` reading an
employee's `managerUserId`), it goes through a Feign HTTP call — never a
cross-schema JPA relationship — even though physically it's still one MySQL
instance. This is what makes the service boundaries real rather than
cosmetic, and what the Resilience4j patterns (timeout/retry/circuit-breaker/
bulkhead/fallback) in the upgrade plan actually protect.

### Indexes (beyond PKs/FKs)
- `employees(manager_user_id)` — Manager dashboard filters by this constantly.
- `tasks(employee_id, status)` — task completion % and pending-task lookups.
- `approval_items(manager_user_id, status)` — Manager's pending-approvals queue.
- `access_requests(status)` — IT's global pending queue (FM-06).

### Constraints
- `users.email` UNIQUE
- `employees.user_id` UNIQUE (one login per employee)
- `tasks.status`, `approval_items.status`, `access_requests.status`,
  `users.role` — all `ENUM`, not free-text, to keep values controlled at the DB
  level (matches the training repo's use of `CHECK`/`ENUM` in `schema.sql`).

---

## 3. MongoDB — Audit Log & Notifications

Two collections, owned by the Node service, no relational joins — each document
is self-contained and carries the IDs it needs to cross-reference back to MySQL
records (by numeric ID, not a foreign key).

```json
// audit_logs collection
{
  "_id": ObjectId("..."),
  "timestamp": ISODate("2026-08-18T10:02:00Z"),
  "actorUserId": 14,
  "actorRole": "HR_ADMIN",
  "action": "EMPLOYEE_CREATED",       // EMPLOYEE_CREATED | TASK_STATUS_CHANGED | APPROVAL_DECIDED | ACCESS_GRANTED | PROFILE_UPDATED
  "targetEmployeeId": 101,
  "details": { "taskName": "Submit ID proof", "newStatus": "COMPLETED" }
}
```

```json
// notifications collection
{
  "_id": ObjectId("..."),
  "type": "CREDENTIAL_EMAIL",         // CREDENTIAL_EMAIL | REMINDER
  "recipientEmail": "raj@company.com",
  "recipientRole": "NEW_HIRE",
  "relatedEmployeeId": 101,
  "message": "Your onboarding account has been created...",
  "status": "SENT",                   // PENDING | SENT | FAILED
  "createdAt": ISODate("2026-08-18T10:02:05Z"),
  "sentAt": ISODate("2026-08-18T10:02:06Z")
}
```

### Indexes
- `audit_logs`: compound index on `{ targetEmployeeId: 1, timestamp: -1 }` — HR's
  per-employee audit view, newest first.
- `notifications`: index on `{ status: 1 }` — to find/retry `FAILED` sends.

---

## 4. Cross-service data flow

```mermaid
sequenceDiagram
    participant React as React Frontend
    participant Java as Java Spring Boot<br/>(MySQL)
    participant Node as Node.js Service<br/>(MongoDB)

    React->>Java: POST /api/employees (HR creates employee)
    Java->>Java: INSERT into users, employees (MySQL)
    Java-->>Node: POST /api/audit-log { EMPLOYEE_CREATED } (async, try/catch)
    Java-->>Node: POST /api/notifications/credential-email
    Node->>Node: Save to audit_logs (MongoDB)
    Node->>Node: Save to notifications + send via Nodemailer
    Java-->>React: 201 Created (employee record)
```

**Key rule:** the calls from Java → Node are wrapped in try/catch and never block
or fail the primary MySQL transaction. If the Node service is down, the employee
is still created — audit/notification just gets skipped or queued for retry.
This is the pattern already validated in the training repo's `mts-backend` →
`mts-notification-service` call.

---

## 5. Local dev setup (Community servers only)

Both MySQL Community Server and MongoDB Community Server run locally as normal —
no license restriction on the *server* side, only on some GUI tooling (see below).

- MySQL: create a schema `eop_core`, run `schema.sql` (tables above) against it.
- MongoDB: create a database `eop_audit`, collections `audit_logs` and
  `notifications` are created automatically on first insert (no DDL needed).
