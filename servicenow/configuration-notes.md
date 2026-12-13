# ServiceNow Configuration Notes

## Configuration Script

Run:

```text
servicenow/scripts/eop_configuration_background.js
```

Run it from:

```text
System Definition → Scripts - Background
```

Use the active Update Set:

```text
EOP ITSM Capstone
```

The script is idempotent and configures the EOP domain foundation.

For complete visual report definitions, run:

```text
servicenow/scripts/eop_report_dashboard_background.js
```

This script updates the six report records with explicit chart type, COUNT aggregation, group-by field, filter, description, publishing, and the EOP ITSM Operations dashboard shell. If Zurich does not expose compatible dashboard-widget metadata, add the six reports manually to the dashboard using the steps below.

## Created Foundation

### Groups

- EOP Service Desk
- EOP Platform Engineering
- EOP Application Support
- EOP Data and Messaging
- EOP Problem Management
- EOP CAB
- EOP Emergency CAB

### Demo users and roles

The script creates demo user records without passwords and tags them as follows:

| User | Group | Role |
|---|---|---|
| eop.service.desk | EOP Service Desk | itil |
| eop.platform.engineer | EOP Platform Engineering | itil |
| eop.problem.manager | EOP Problem Management | problem_admin |
| eop.change.manager | EOP CAB | change_manager |

Set passwords manually after execution. Never place passwords in the script or screenshots.

### Services and CIs

Services:

- Employee Onboarding Platform
- Access Provisioning Service
- Onboarding Workflow Service

CIs:

- EOP API Gateway
- EOP Auth Service
- EOP Employee Service
- EOP Workflow Service
- EOP Audit Service
- EOP Kafka
- EOP MySQL
- EOP MongoDB
- EOP Kubernetes Cluster

### Custom tables

- `u_eop_onboarding_case` — domain onboarding lifecycle data.
- `u_eop_access_provisioning` — domain access fulfillment data.
- `u_eop_alert_event` — integration evidence, fingerprints, recurrence, and record references.

Incidents, Problems, Changes, Users, CIs, and Known Errors use standard ServiceNow tables/fields.

### SLAs

- EOP P1 Incident Response
- EOP P2 Incident Response
- EOP P3 Incident Response
- EOP P4 Incident Response

Verify actual schedule spans in `System Scheduler → Schedules` and confirm start, pause, and stop conditions on each SLA.

### Catalog

Catalog item:

```text
Request Employee Access Provisioning
```

Variables:

- Employee
- Department
- Manager
- Requested Role
- Environment
- Business Justification

### Notification

```text
EOP P1 P2 Incident Notification
```

Verify event registration, recipients, group routing, and email delivery in the Zurich UI.

## Focused Reports

The report generator creates or updates six visual report definitions:

1. EOP Open Incidents by Priority — `incident`, donut, grouped by `priority`
2. EOP SLA Breaches — `task_sla`, bar, grouped by `sla`
3. EOP Open Problems by State — `problem`, donut, grouped by `state`
4. EOP Changes by Type — `change_request`, column, grouped by `type`
5. EOP Access Provisioning by Status — `u_eop_access_provisioning`, donut, grouped by `u_provisioning_status`
6. EOP Alert Events by Service — `u_eop_alert_event`, column, grouped by `u_service_name`

Every report uses explicit `COUNT` operation/aggregation and an EOP-scoped filter. Run the generator after the foundation script so the current `u_eop_*` table names are used.

## Report Completion Guide

For each report:

1. Navigate to **All → Reports → View / Run**.
2. Search by the exact EOP report title.
3. Open the report.
4. Confirm the source table.
5. Confirm the filter.
6. Select the visual type.
7. Set the group-by field.
8. Set aggregation to **Count**.
9. Add a useful title and description.
10. Save and run.
11. Add it to **EOP ITSM Operations**.

### Report 1 — Open Incidents by Priority

- Table: `incident`
- Filter: `Active is true`
- Visualization: Column or donut
- Group by: `Priority`
- Aggregation: Count

### Report 2 — SLA Breaches

- Table: `task_sla`
- Filter: `Stage is Breached`
- Visualization: List or column
- Group by: `Task type` or `SLA definition`
- Aggregation: Count

### Report 3 — Open Problems by State

- Table: `problem`
- Filter: `Active is true`
- Visualization: Donut or column
- Group by: `State`
- Aggregation: Count

### Report 4 — Changes by Type

- Table: `change_request`
- Filter: `Active is true`
- Visualization: Column
- Group by: `Type`
- Aggregation: Count

### Report 5 — Access Provisioning by Status

- Table: `u_eop_access_provisioning`
- Filter: `Active is true`
- Visualization: Donut
- Group by: `u_provisioning_status`
- Aggregation: Count

### Report 6 — Alert Events by Service

- Table: `u_eop_alert_event`
- Filter: `Active is true`
- Visualization: Column
- Group by: `u_service_name`
- Aggregation: Count

## Dashboard Completion

Open:

```text
Self-Service → Dashboards → EOP ITSM Operations
```

Add these report widgets:

- Open Incidents by Priority
- SLA Breaches
- Open Problems by State
- Changes by Type
- Access Provisioning by Status
- Alert Events by Service

Recommended layout:

```text
Row 1: Incidents by Priority | SLA Breaches
Row 2: Open Problems | Changes by Type
Row 3: Access Provisioning | Alert Events by Service
```

## Flow Designer Items

Create these manually in Flow Designer and capture them in the Update Set:

- EOP Standard Change Approval
- EOP Normal Change CAB Approval
- EOP Catalog Access Fulfillment

Do not insert Flow Designer internal records directly.

## Validation Evidence

Capture screenshots of:

- Groups and role assignments
- Services and CIs
- Custom tables and fields
- P1–P4 SLAs and schedules
- Catalog item and variables
- Notification and recipients
- Each completed report visualization
- Dashboard with six widgets
- Incident created from Alertmanager
- Problem with linked Incidents and Known Error flag
- Change with linked Problem/Incident and CAB approval
