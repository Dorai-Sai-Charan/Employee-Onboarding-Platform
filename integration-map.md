# SRE → ITSM Integration Map

## Runtime Data Flow

```text
EOP services
→ OpenTelemetry Collector
→ Prometheus metrics
→ Prometheus alert rules
→ Alertmanager grouping/repeat
→ EOP ITSM bridge
→ ServiceNow Incident
```

## Service/CI Mapping

| Alert service | Business service | CI | Assignment group |
|---|---|---|---|
| api-gateway | Employee Onboarding Platform | EOP API Gateway | EOP Platform Engineering |
| auth-service | Employee Onboarding Platform | EOP Auth Service | EOP Application Support |
| employee-service | Employee Onboarding Platform | EOP Employee Service | EOP Application Support |
| workflow-service | Onboarding Workflow Service | EOP Workflow Service | EOP Application Support |
| audit-service | Employee Onboarding Platform | EOP Audit Service | EOP Application Support |
| kafka | Employee Onboarding Platform | EOP Kafka | EOP Data and Messaging |

## Alert-to-Priority Mapping

| Alert | Condition | Priority |
|---|---|---|
| EOPDemoServiceDown | Availability equals zero | P1 |
| EOPDemoHttp500Rate | 5xx rate above 5% | P2 |
| EOPDemoHighLatency | p95 latency above 500ms | P3 |
| EOPDemoWorkflowBacklog | Backlog above 50 | P4 |

## SLO-to-SLA Mapping

| SRE SLO/SLI | Target | ServiceNow SLA |
|---|---:|---|
| API availability | 99.0% | P1/P2 Incident Response |
| API p95 latency | < 500ms | P2/P3 Incident Response |
| Employee creation success | 99.0% | Employee service Incident SLA |
| Workflow completion | Within defined workflow target | Workflow support SLA |
| Event processing | Within 60 seconds | Data and Messaging Incident SLA |
| Audit processing | Within 60 seconds | Audit/notification Incident SLA |

## ITIL Lifecycle

```text
Actionable alert
→ Incident with service, CI, caller, group, impact, urgency, priority, and SLA
→ Repeated fingerprint updates the same Incident
→ Three firing notifications create/associate a Problem
→ Problem RCA confirms cause and workaround
→ Problem Known Error flag is set to true
→ Standard or Normal Change is linked for permanent remediation
→ Alert resolves
→ Incident recovery work note and resolution
→ Problem/Change review and closure
```

## Correlation and Safety

- Alertmanager fingerprint is the primary deduplication key.
- Alert Event records persist the Incident, Problem, and recurrence references.
- Only actionable alerts are routed to ServiceNow.
- Emergency Changes are never created automatically.
- Payloads are sanitized; credentials, tokens, passwords, and employee identifiers are excluded.
