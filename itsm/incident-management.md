# Incident Management — Employee Onboarding Platform

## Purpose
Incident Management restores normal service quickly and limits the impact of failures affecting employee onboarding, approvals, access provisioning, notifications, and audit processing.

An Incident is not an RCA record. It records the current service disruption, ownership, communication, SLA, mitigation, and recovery evidence.

## Intake Sources

- Service Desk and user requests
- HR/Admin onboarding support requests
- IT access-provisioning requests
- Prometheus/Alertmanager monitoring alerts
- Kubernetes health checks
- Kafka, database, and notification monitoring

Only actionable alerts should create Incidents. Alert routing must use a severity threshold, minimum duration, service/CI mapping, and deduplication key.

## Incident Workflow

```text
Intake
→ Categorize and identify service/CI
→ Assess impact and urgency
→ Calculate P1–P4 priority
→ Assign resolver group
→ Start SLA
→ Acknowledge and investigate
→ Mitigate or restore service
→ Validate metrics and function
→ Resolve
→ Close after confirmation
```

## Impact Definitions

Impact and urgency are integer ServiceNow values. Fractions such as `1/2` or `2/3` must not be entered into ServiceNow; they describe alternative business examples, not field values.

| Impact | Meaning | EOP example |
|---:|---|---|
| 1 — High | Enterprise-wide, mission-critical, or complete service impact | Workflow service unavailable; all onboarding blocked |
| 2 — Medium | Multiple teams or a significant part of onboarding is affected | Access provisioning delayed for several departments |
| 3 — Low | Isolated user/request or limited non-critical degradation | One access request is delayed |

## Urgency Definitions

| Urgency | Meaning | EOP example |
|---:|---|---|
| 1 — High | Immediate action required; no acceptable workaround | New-hire start date is today and required access is unavailable |
| 2 — Medium | Workaround exists but same-day action is required | Workflow is delayed but still processing |
| 3 — Low | Can be handled through the normal support queue | Minor reporting or catalog issue |

## Complete Priority Matrix

ServiceNow calculates the priority from integer Impact and Urgency values. The project uses this operational mapping:

| Impact \\ Urgency | 1 — High | 2 — Medium | 3 — Low |
|---|---:|---:|---:|
| 1 — High | P1 | P2 | P3 |
| 2 — Medium | P2 | P3 | P4 |
| 3 — Low | P3 | P4 | P4 |

| Priority | Exact Impact/Urgency combinations | EOP example | Response target | Resolution target |
|---|---|---|---:|---:|
| P1 Critical | Impact 1 + Urgency 1 | Platform unavailable; onboarding completely blocked | 15 minutes | 4 hours or workaround |
| P2 High | Impact 1 + Urgency 2, or Impact 2 + Urgency 1 | Major workflow/API degradation | 30 minutes | 8 hours |
| P3 Moderate | Impact 1 + Urgency 3, Impact 2 + Urgency 2, or Impact 3 + Urgency 1 | High latency or partial degradation with workaround | 4 business hours | 3 business days |
| P4 Low | Impact 2 + Urgency 3, Impact 3 + Urgency 2, or Impact 3 + Urgency 3 | Limited backlog or isolated request issue | 1 business day | 5 business days |

## Alert Mapping

| Alert | Priority | Service/CI | Resolver group |
|---|---|---|---|
| `EOPDemoServiceDown` | P1 | Onboarding Workflow Service / EOP Workflow Service | EOP Platform Engineering |
| `EOPDemoHttp500Rate` | P2 | Onboarding Workflow Service / EOP Workflow Service | EOP Application Support |
| `EOPDemoHighLatency` | P3 | Onboarding Workflow Service / EOP Workflow Service | EOP Application Support |
| `EOPDemoWorkflowBacklog` | P4 | Onboarding Workflow Service / EOP Workflow Service | EOP Application Support |

## Required Incident Details

Every alert-created Incident should contain:

- Alert name and fingerprint
- Summary and description
- Impact, urgency, and priority
- Business service
- Configuration item
- Caller or monitoring integration user
- Assignment group
- Alert start time
- Runbook reference
- Work notes and mitigation timeline
- Related Problem when recurrence is confirmed
- SLA task and current SLA stage

## Escalation Matrix

| Condition | First owner | Escalation |
|---|---|---|
| P1 or service unavailable | EOP Platform Engineering | Service owner and Emergency CAB immediately |
| P2 API/workflow degradation | EOP Application Support | Platform Engineering if not mitigated within 30 minutes |
| Kafka/MySQL/MongoDB issue | EOP Data and Messaging | Platform Engineering if dependency impact grows |
| P3/P4 | EOP Service Desk or Application Support | Resolver group on SLA warning/breach |

## Closure Criteria

An Incident can be resolved when:

1. The alert is resolved.
2. The affected service/CI is healthy.
3. The relevant SLO is back within target.
4. A workaround or fix is documented.
5. Related Problem and Change references are recorded when applicable.
6. Recovery work notes contain validation evidence.

## Demo Evidence

For each P1–P4 scenario capture:

1. Synthetic exporter state.
2. Prometheus alert in Firing state.
3. Alertmanager notification.
4. ServiceNow Incident showing priority, service, CI, group, caller, and SLA.
5. Recovery state and resolution work note.

## SLA Operating Rules

| Priority | SLA name | Schedule | Start | Pause | Stop | Breach escalation |
|---|---|---|---|---|---|---|
| P1 | EOP P1 Incident Response | 24×7 | Active incident with priority 1 | On Hold when approved | Resolved/Closed | Emergency CAB and service owner |
| P2 | EOP P2 Incident Response | 24×7 | Active incident with priority 2 | On Hold when approved | Resolved/Closed | Platform lead on warning/breach |
| P3 | EOP P3 Incident Response | Business hours | Active incident with priority 3 | On Hold when approved | Resolved/Closed | Resolver group manager |
| P4 | EOP P4 Incident Response | Business hours | Active incident with priority 4 | On Hold when approved | Resolved/Closed | Service Desk lead |

Use SLA warning checkpoints at 50%, 75%, and 90%. Record the reason if a priority is changed after investigation.

## Service, CI, and Assignment Mapping

| Service | CI | Assignment group | Typical intake |
|---|---|---|---|
| Employee Onboarding Platform | EOP API Gateway/Auth/Employee CIs | EOP Application Support | Login, employee, profile |
| Onboarding Workflow Service | EOP Workflow Service | EOP Application Support | Tasks, approvals, backlog |
| Access Provisioning Service | EOP Workflow Service/EOP Kafka | EOP Application Support/Data and Messaging | Access/equipment requests |
| Audit and Notification Service | EOP Audit Service/EOP MongoDB | EOP Application Support | Audit/reminder failure |
| Platform Infrastructure | EOP Kubernetes Cluster/EOP Kafka/MySQL | EOP Platform Engineering/Data and Messaging | Availability/capacity |

## Major Incident and Communications Procedure

For P1 incidents:

1. Declare a Major Incident and assign an Incident Commander.
2. Notify EOP Platform Engineering, the service owner, and Emergency CAB.
3. Open a communication channel and record the channel in work notes.
4. Publish updates at least every 30 minutes or when the impact changes.
5. Record current impact, workaround, next action, and next update time.
6. Confirm recovery using Prometheus/Grafana and the affected service workflow.
7. Schedule a Post-Incident Review and create/update a Problem.

Communication template:

```text
Incident:
Business service/CI:
Impact:
Start time:
Current status:
Workaround:
Incident Commander:
Next action:
Next update:
```

## Reassessment, Reopen, and Closure

Reassess Impact, Urgency, Priority, CI, and assignment group whenever scope changes. A resolved Incident may be reopened if the alert returns before closure or the requester cannot confirm restoration. Closure requires recovery evidence, resolution code, work notes, linked Problem/Change references, and no missing mandatory fields.

## Operational KPIs

Report at least:

- Mean Time to Acknowledge (MTTA)
- Mean Time to Resolve (MTTR)
- P1/P2 count
- SLA breach count
- Repeat Incident rate
- Incidents by service/CI
- Incidents created from monitoring
