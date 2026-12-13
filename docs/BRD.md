# Business Requirements Document (BRD)
## Employee Onboarding Platform (EOP)

| Field | Value |
|---|---|
| Version | 1.0 |
| Date | 2026-08-17 |
| Status | Draft |
| Prepared for | Employee Onboarding Platform project |

---

## 1. Purpose

EOP replaces ad hoc email/spreadsheet tracking of new-hire onboarding with a single
system that gives each stakeholder — HR, the new hire, their manager, and IT — a
role-specific view of what needs to happen, who owns it, and whether it's done.

## 2. Business Objectives

| ID | Objective |
|---|---|
| BO-1 | Give every new hire one place to see and complete their own onboarding tasks. |
| BO-2 | Give HR/Admin full visibility and control over every new hire's onboarding status. |
| BO-3 | Let managers approve onboarding-related items for their own direct reports only. |
| BO-4 | Let IT track and fulfill access/equipment requests per new hire without manual chasing. |
| BO-5 | Maintain an auditable record of who did what, and when. |

## 3. Scope

### 3.1 In Scope
- Four roles: HR/Admin, New Hire, Manager, IT — with role-based login.
- HR-created employee records with auto-emailed login credentials.
- Single onboarding checklist per employee (task tracking, status updates).
- Manager approval workflow for onboarding-related approval items.
- IT access/equipment request workflow.
- Role-scoped progress dashboards (overall %, task %, profile %, access %).
- Activity audit log.
- Reminders for pending/overdue items.

### 3.2 Out of Scope (deferred by decision, not oversight)
- Task templates per department/role — one standard checklist for all.
- Region-specific compliance paperwork (I-9/W-4, right-to-work) and e-signature.
- External system integrations: HRIS, payroll, Active Directory/Okta provisioning,
  DocuSign, calendar sync.

## 4. Stakeholders / User Roles

| Role | Business Role |
|---|---|
| HR/Admin | Owns the onboarding process end-to-end; creates records, assigns/edits tasks, monitors all employees, reviews audit trail. |
| New Hire | The employee going through onboarding; completes their own tasks and profile. |
| Manager | The new hire's direct manager; approves onboarding-related approvals for their own reports only. |
| IT | Fulfills access/equipment needs (laptop, accounts, system access) for new hires. |

## 5. Business Requirements

| ID | Requirement |
|---|---|
| BR-01 | HR/Admin can create an employee onboarding record (name, email, department, assigned manager). |
| BR-02 | On record creation, the system provisions a login account and emails the new hire their credentials. |
| BR-03 | HR/Admin can view and manage (add/edit) the onboarding checklist for any employee. |
| BR-04 | HR/Admin can see an onboarding progress dashboard and timeline for every new hire. |
| BR-05 | HR/Admin can see the status of each employee's manager approvals and IT access requests. |
| BR-06 | The system maintains an audit log of key user activities, viewable by HR/Admin as short activity entries. |
| BR-07 | New Hire can view their onboarding checklist and update the status of tasks assigned to them. |
| BR-08 | New Hire can fill in and update their own personal profile details. |
| BR-09 | New Hire can see their task-completion percentage and profile-completion percentage. |
| BR-10 | New Hire can see the status of their pending manager approvals and IT access requests. |
| BR-11 | Manager can view onboarding progress only for their own direct reports. |
| BR-12 | Manager can approve/reject approval items assigned to them for their direct reports. |
| BR-13 | IT can see a queue of access requests across all new hires. |
| BR-14 | IT can open an individual employee and view/grant the specific access items required. |
| BR-15 | IT can see pending vs. granted access status/percentage. |
| BR-16 | The system sends reminders to the responsible role for pending/overdue tasks, approvals, and access requests. |
| BR-17 | Every user is restricted to the functionality appropriate to their role (role-based login). |

## 6. Assumptions
- HR/Admin is the only role that can create employee/user records — no self-registration.
- Every employee has exactly one manager assigned at creation time.
- Outbound email delivery (for credentials and reminders) is available to the system.

## 7. Constraints
- Single, standard onboarding checklist — not customized per department or role.
- No third-party system integrations in this phase.

## 8. Success Criteria
- HR can onboard a new hire and track their status without leaving the system.
- New hires reach 100% checklist/profile completion inside the tool, without offline follow-ups.
- Manager approvals and IT access requests are resolved with visible status, no email chasing.
- Every significant action is traceable in the audit log.

## 9. Open Questions / Risks
- Which email delivery mechanism will send credentials and reminders? (needs a decision before build)
- What happens if an employee has no manager assigned yet at record-creation time?
- Password reset/forgot-password flow is not yet defined — needs a decision.
