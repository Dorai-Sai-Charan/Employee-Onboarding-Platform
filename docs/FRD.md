# Functional Requirements Document (FRD)
## Employee Onboarding Platform (EOP)

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-08-17 |
| Status | Draft |
| Related | [BRD.md](BRD.md), [SRS.md](SRS.md) |

This document details *how* each SRS feature behaves — actors, triggers, flow,
and business rules — at a level developers can build directly from.

---

## FM-01: Role-Based Login
**Traces to:** SRS-FR-01, SRS-FR-02, SRS-FR-03

- **Actors:** HR/Admin, New Hire, Manager, IT
- **Trigger:** User submits email + password on the login page.
- **Preconditions:** User account exists (created by HR/Admin, directly or via employee creation).
- **Main Flow:**
  1. User enters email + password.
  2. System validates credentials.
  3. On success, system reads the user's role and redirects to that role's dashboard.
  4. On failure, system shows a generic invalid-credentials error (no hint whether email or password was wrong).
- **Business Rules:**
  - No self-registration; accounts are only created by HR/Admin (directly, or automatically via FM-02).
  - Every API endpoint re-checks the caller's role server-side; UI-level hiding is not sufficient.
  - A Manager can only ever query/act on data for employees whose `managerId` matches them.
  - IT can only see access-related data (FM-06), never tasks or approvals.
- **Open item:** Forgot-password flow not yet defined — flag before build.

---

## FM-02: Employee Record Creation & Credential Provisioning
**Traces to:** SRS-FR-04, SRS-FR-05

- **Actor:** HR/Admin
- **Trigger:** HR/Admin submits "Add Employee" form.
- **Preconditions:** HR/Admin is logged in.
- **Main Flow:**
  1. HR/Admin enters: full name, email, department, manager (select from existing users with role MANAGER).
  2. System creates the `Employee` record with status `NOT_STARTED`.
  3. System creates a linked `User` account with role `NEW_HIRE` and a generated temporary password.
  4. System emails the new hire their login email + temporary credentials.
  5. Employee now appears in HR/Admin's and their Manager's dashboards.
- **Business Rules:**
  - Email must be unique across `User` accounts.
  - A manager must be selected at creation time (no unassigned employees).
  - Employee status auto-transitions: `NOT_STARTED` → `IN_PROGRESS` (first task/profile field completed) → `COMPLETED` (100% tasks + profile + approvals + access).
- **Audit:** Logs `EMPLOYEE_CREATED` entry, actor = HR/Admin.

---

## FM-03: New Hire Profile Completion
**Traces to:** SRS-FR-06, SRS-FR-07

- **Actor:** New Hire
- **Trigger:** New Hire opens "My Profile."
- **Main Flow:**
  1. New Hire views their profile fields (personal details).
  2. New Hire edits/fills fields and saves.
  3. System recalculates `profileCompletionPct` = (filled required fields / total required fields).
  4. Updated percentage is shown to New Hire and reflected on HR/Admin's dashboard for that employee.
- **Business Rules:**
  - A fixed set of required profile fields defines 100% — no per-department variation.
- **Audit:** Logs `PROFILE_UPDATED` entry, actor = New Hire.

---

## FM-04: Task Checklist Management
**Traces to:** SRS-FR-08, SRS-FR-09, SRS-FR-10

- **Actors:** HR/Admin (manage tasks), New Hire (update own-owned task status)
- **Trigger (HR):** HR/Admin adds/edits a task on an employee's checklist.
- **Trigger (New Hire):** New Hire changes the status of a task they own.
- **Main Flow (HR):**
  1. HR/Admin opens an employee's checklist.
  2. HR/Admin adds a task: title, owner role (defaults to NEW_HIRE, but can be any role for visibility), due date (optional).
  3. HR/Admin can edit or remove a task before it's completed.
- **Main Flow (New Hire):**
  1. New Hire opens their checklist, filtered to tasks owned by NEW_HIRE.
  2. New Hire marks a task's status (e.g. Pending → In Progress → Completed).
  3. System stamps `completedDate` when status becomes Completed.
  4. System recalculates task-completion percentage for the employee.
- **Business Rules:**
  - Only the role that owns a task may change its status (New Hire changes NEW_HIRE-owned tasks; Manager approvals and IT access items are handled via their own modules, FM-05/FM-06, not this generic task list).
  - Task-completion % = completed tasks / total tasks for that employee.
- **Audit:** Logs `TASK_CREATED`, `TASK_STATUS_CHANGED` entries.

---

## FM-05: Manager Approval Workflow
**Traces to:** SRS-FR-11, SRS-FR-12, SRS-FR-17

- **Actors:** Manager (approve/reject), HR/Admin (view status), New Hire (view status)
- **Trigger:** An approval item exists for one of the manager's direct reports (created by HR/Admin as part of onboarding setup).
- **Main Flow:**
  1. Manager logs in and sees "Approvals" list, scoped to their direct reports only.
  2. Manager opens an approval item and selects Approve or Reject (optionally with a comment).
  3. System updates the item's status and timestamps the decision.
  4. Status becomes visible to HR/Admin (per-employee detail view) and to the New Hire (read-only).
- **Business Rules:**
  - A manager can only see/act on approval items where `ApprovalItem.employeeId.managerId == manager.userId`.
  - Rejected items are visible to HR/Admin for follow-up; no automated escalation in this phase.
- **Audit:** Logs `APPROVAL_DECIDED` entry, actor = Manager, includes decision.

---

## FM-06: IT Access Request Workflow
**Traces to:** SRS-FR-13, SRS-FR-14, SRS-FR-15, SRS-FR-18

- **Actors:** IT (grant access), HR/Admin (view status), New Hire (view status)
- **Trigger:** Access request items exist for a new hire (created by HR/Admin as part of onboarding setup, e.g. "Laptop," "Email account," "VPN access").
- **Main Flow:**
  1. IT logs in and sees a queue of all pending access requests across employees.
  2. IT opens a specific employee to see the full list of access items required for them.
  3. IT marks an item as Granted (status PENDING → GRANTED), optionally with a note.
  4. System recalculates access-completion percentage for that employee and overall.
- **Business Rules:**
  - IT sees access requests across *all* employees (not scoped like Manager) — it's a single shared queue.
  - IT has no visibility into tasks or approvals — only access items.
- **Audit:** Logs `ACCESS_GRANTED` entry, actor = IT.

---

## FM-07: Dashboards & Progress Tracking
**Traces to:** SRS-FR-16 – SRS-FR-19

| Role | Dashboard Contents |
|---|---|
| HR/Admin | All employees; per-employee: status, timeline, task %, profile %, approval status, access %. |
| Manager | Only direct reports; per-report: status, task %, and their own pending approvals. |
| IT | Access-request queue (all employees); per-employee access % and pending count. |
| New Hire | Own record only: task %, profile %, approval status, access status. |

- **Business Rule:** Every dashboard computes percentages live from underlying Task/Approval/Access records — no separately stored "progress" value that can drift out of sync.

---

## FM-08: Audit Log
**Traces to:** SRS-FR-20, SRS-FR-21

- **Actor (viewer):** HR/Admin
- **Trigger:** Any state-changing action across FM-02 through FM-06.
- **Main Flow:**
  1. Each action writes one `AuditLogEntry`: timestamp, actor, role, action, target employee.
  2. HR/Admin opens "Audit Log," sees entries as a reverse-chronological list of short headlines (e.g. *"Jane (HR) created employee record for Raj — 2026-08-17 10:02"*, *"Raj (New Hire) completed task 'Submit ID proof' — 2026-08-17 14:20"*).
  3. HR/Admin can filter by employee.
- **Business Rules:**
  - Log entries are immutable — no edit/delete.
  - Every action in FM-02 through FM-06 must produce exactly one entry (see each module's "Audit" line above).

---

## FM-09: Reminders
**Traces to:** SRS-FR-22

- **Trigger:** A task, approval, or access item remains in a non-final status past a defined threshold (e.g. 2 days pending).
- **Main Flow:**
  1. System periodically checks for items pending past the threshold.
  2. System emails the item's owning role (New Hire, Manager, or IT) a reminder listing their pending item(s).
- **Business Rules:**
  - Reminders target the *owning role* of the item, not HR/Admin (HR sees everything already via the dashboard).
  - No reminder is sent for items already Completed/Approved/Granted.
- **Open item:** Exact pending-threshold value and check frequency need a decision before build.
