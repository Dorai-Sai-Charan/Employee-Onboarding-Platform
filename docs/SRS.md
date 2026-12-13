# Software Requirements Specification (SRS)
## Employee Onboarding Platform (EOP)

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-08-17 |
| Status | Draft |
| Related | [BRD.md](BRD.md), [FRD.md](FRD.md) |

---

## 1. Introduction

### 1.1 Purpose
Defines the system-level functional and non-functional requirements for EOP,
translating the business requirements in [BRD.md](BRD.md) into requirements a
system can be built against.

### 1.2 Intended Audience
Developers and reviewers working on `server-node` / `server-java` and any future
frontend for this project.

### 1.3 Definitions
| Term | Meaning |
|---|---|
| EOP | Employee Onboarding Platform |
| Task | A single checklist item owned by a specific role, tied to one employee's onboarding. |
| Approval Item | An onboarding-related item that a Manager must approve/reject for their direct report. |
| Access Request | An IT-owned item representing equipment/system access a new hire needs (e.g. laptop, email account). |
| Audit Log Entry | A short, timestamped record of one user action, shown as a headline/point in the audit log. |

## 2. Overall Description

### 2.1 Product Perspective
EOP extends the existing Employee + OnboardingTask domain already present in this
repo (`server-node`, `server-java`) by adding: user accounts with roles, manager
approvals, IT access requests, an audit log, and reminders. It does not replace
the existing Employee/Task concepts — it adds ownership, roles, and workflow
around them.

### 2.2 User Classes and Characteristics

| Role | Access Level |
|---|---|
| HR/Admin | Full access: all employees, all tasks, all approvals, all access requests, audit log. |
| New Hire | Access to own employee record, own tasks, own profile, read-only view of own approvals/access status. |
| Manager | Access to onboarding progress and approval items for their direct reports only. |
| IT | Access to the access-request queue and access items across all employees; no visibility into unrelated task/approval data. |

### 2.3 Operating Environment
Web application, browser-based UI (consistent with the existing `server-node`
Express + static frontend), backed by a database (existing SQLite/MongoDB setup).

### 2.4 Design Constraints
- One standard onboarding checklist — no per-department/role templates.
- No external system integrations (HRIS, payroll, AD/Okta, DocuSign, calendar).
- Role assignment is set by HR/Admin at account creation; no self-service role change.

### 2.5 Assumptions and Dependencies
- An outbound email capability exists/will be added for credential delivery and reminders.
- Each employee has one manager assigned.

## 3. System Features (Functional Requirements)

Each feature below is expanded into detailed flows in [FRD.md](FRD.md).

### 3.1 Authentication & Role-Based Access — *Must Have*
- SRS-FR-01: System supports login via email + password.
- SRS-FR-02: On successful login, system routes the user to the view for their role (HR/Admin, New Hire, Manager, IT).
- SRS-FR-03: All server-side endpoints enforce role-based authorization, not just UI hiding.

### 3.2 Employee Record Management (HR/Admin) — *Must Have*
- SRS-FR-04: HR/Admin creates an employee record (name, email, department, manager).
- SRS-FR-05: On creation, system generates a login account and emails credentials to the new hire.

### 3.3 Profile Management (New Hire) — *Must Have*
- SRS-FR-06: New Hire can view/edit their personal profile fields.
- SRS-FR-07: System computes and displays a profile-completion percentage.

### 3.4 Task Checklist Management — *Must Have*
- SRS-FR-08: HR/Admin can add/edit tasks for any employee; each task has an owning role.
- SRS-FR-09: New Hire can update the status of tasks owned by their role.
- SRS-FR-10: System computes and displays task-completion percentage per employee.

### 3.5 Manager Approval Workflow — *Must Have*
- SRS-FR-11: System presents Manager a list of approval items for their direct reports only.
- SRS-FR-12: Manager can approve or reject each item; status is visible to HR/Admin and the New Hire.

### 3.6 IT Access Request Workflow — *Must Have*
- SRS-FR-13: System presents IT a queue of access requests across all employees.
- SRS-FR-14: IT can open an employee and view/grant the specific access items listed.
- SRS-FR-15: System computes pending vs. granted access percentage, per employee and overall.

### 3.7 Dashboards & Progress Tracking — *Must Have*
- SRS-FR-16: HR/Admin dashboard shows all employees with progress/timeline.
- SRS-FR-17: Manager dashboard shows only their direct reports' progress.
- SRS-FR-18: IT dashboard shows the access-request queue and access percentage.
- SRS-FR-19: New Hire dashboard shows own task %, profile %, and approval/access status.

### 3.8 Audit Log — *Must Have*
- SRS-FR-20: System logs key actions (task status change, approval decision, access granted, record created, etc.) as short entries: timestamp, actor, action.
- SRS-FR-21: HR/Admin can view the audit log, grouped/filterable by employee or user.

### 3.9 Reminders — *Should Have*
- SRS-FR-22: System sends a reminder (email) to the responsible role when a task, approval, or access item is pending past a defined threshold.

## 4. External Interface Requirements
- **User interface:** Web browser, role-specific views/dashboards.
- **Email interface:** Outbound email for (a) credential delivery on account creation, (b) reminders. No inbound email handling required.

## 5. Non-Functional Requirements

| Category | Requirement |
|---|---|
| Security | Passwords stored hashed, never in plaintext or logs. All authorization checks enforced server-side. |
| Security | A role must only be able to read/write data explicitly permitted to it (e.g., Manager cannot query another manager's reports). |
| Usability | Each role sees only the actions relevant to it — no shared "everything" screen. |
| Reliability | Task/approval/access status changes must be persisted immediately and reflected consistently across all role views. |
| Maintainability | Task/Approval/Access items share a common "ownable item with status" shape where practical, to avoid duplicated logic per role. |
| Auditability | Every state-changing action produces exactly one audit log entry. |

## 6. Data Requirements (Entity Overview)

Builds on the existing `Employee` (`employeeId`, `fullName`, `department`, `status`)
and `OnboardingTask` (`taskId`, `employeeId`, `taskName`, `status`, `completedDate`)
entities already in the codebase, extended as follows:

| Entity | Key Fields | Notes |
|---|---|---|
| User/Account | userId, email, passwordHash, role, employeeId (nullable for non-employee roles) | Role ∈ {HR_ADMIN, NEW_HIRE, MANAGER, IT} |
| Employee | employeeId, fullName, email, department, managerId, status, profileFields..., profileCompletionPct | Extends existing entity with email, managerId, profile fields |
| Task | taskId, employeeId, taskName, ownerRole, status, completedDate | Extends existing entity with ownerRole |
| ApprovalItem | approvalId, employeeId, managerId, title, status (PENDING/APPROVED/REJECTED), decidedDate | New entity |
| AccessRequest | accessId, employeeId, itemName, status (PENDING/GRANTED), grantedDate | New entity |
| AuditLogEntry | logId, timestamp, actorUserId, actorRole, action, targetEmployeeId | New entity |

## 7. Traceability (BRD → SRS)

| BRD Requirement | SRS Requirement(s) |
|---|---|
| BR-01, BR-02 | SRS-FR-04, SRS-FR-05 |
| BR-03 | SRS-FR-08 |
| BR-04 | SRS-FR-16 |
| BR-05 | SRS-FR-16 (via approval/access status surfaced to HR) |
| BR-06 | SRS-FR-20, SRS-FR-21 |
| BR-07 | SRS-FR-09 |
| BR-08, BR-09 | SRS-FR-06, SRS-FR-07, SRS-FR-10 |
| BR-10 | SRS-FR-19 |
| BR-11, BR-12 | SRS-FR-11, SRS-FR-12, SRS-FR-17 |
| BR-13, BR-14, BR-15 | SRS-FR-13, SRS-FR-14, SRS-FR-15, SRS-FR-18 |
| BR-16 | SRS-FR-22 |
| BR-17 | SRS-FR-01, SRS-FR-02, SRS-FR-03 |
