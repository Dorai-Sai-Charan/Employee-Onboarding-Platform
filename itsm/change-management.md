# Change Management — Employee Onboarding Platform

## Purpose
Change Management ensures that permanent remediation is assessed, approved, scheduled, implemented, validated, and reviewed without introducing avoidable risk.

## RFC Template

| Field | Standard | Normal | Emergency | Evidence |
|---|---|---|---|---|
| Short description | Required | Required | Required | Clear outcome |
| Business justification | Required | Required | Required | Incident/Problem/SLO |
| Related Incident/Problem | Required when applicable | Required | Required | INC/PRB numbers |
| Business service/CI | Required | Required | Required | Service/CI reference |
| Risk and impact | Low/predefined | Assessed and approved | Rapid assessment | Risk rationale |
| Implementation plan | Fixed model | Detailed steps | Immediate steps | Owner/timestamps |
| Test/validation plan | Fixed checks | Detailed checks | Recovery checks | Prometheus/Grafana evidence |
| Backout plan | Fixed model | Detailed rollback | Immediate rollback | Trigger and steps |
| Maintenance window | Scheduled | Scheduled | Emergency window | Change calendar |
| Approval | Model approval | Technical + CAB | Emergency CAB | Approval history |
| PIR | If failed/changed model | Required | Mandatory | Review record |

A Request for Change is the controlled proposal and approval record. It must link the Problem and Incident when the change addresses a monitored recurring failure.

## Risk, Impact, and Approval Matrix

| Change type | Risk criteria | Technical approval | CAB | Emergency CAB | PIR |
|---|---|---|---|---|---|
| Standard | Low, repeatable, reversible, approved model | Model owner | Not normally required | No | If failure/model change |
| Normal | Medium/high or non-repeatable | Required | Required | No | Required |
| Emergency | Active P1 restoration or critical risk | Expedited | No | Required | Mandatory |

## Change Types

### Standard

A low-risk, repeatable, documented, and pre-authorized procedure.

EOP example:

```text
Scale workflow-service consumers using the approved capacity runbook in the demo environment.
```

Required controls:

- Approved model
- Fixed implementation steps
- Fixed validation steps
- Fixed backout steps
- Authorized assignment group

### Normal

A planned change requiring impact/risk assessment and approval before implementation.

EOP example:

```text
Modify workflow consumer concurrency and Kubernetes resource limits to prevent recurring backlog.
```

Required controls:

- Technical review
- Risk assessment
- CAB approval
- Scheduled window
- Test plan
- Backout plan
- Post-implementation review

### Emergency

An urgent change required to restore a P1 service or reduce critical risk.

EOP example:

```text
Immediately increase workflow capacity during a complete onboarding outage.
```

Emergency changes require Emergency CAB authorization and a mandatory post-implementation review. The alert bridge never creates an Emergency Change automatically.

## Standard Change Flow

```text
Create Standard Change
→ Validate approved model
→ Auto-approve
→ Schedule
→ Implement
→ Verify service/SLO recovery
→ Close
```

## Normal Change/CAB Flow

```text
Create Normal Change
→ Risk and impact assessment
→ Technical approval
→ CAB approval
→ Schedule
→ Implement
→ Validate metrics and functionality
→ Post-implementation review
→ Close
```

## Emergency Flow

```text
P1 Incident
→ Emergency RFC
→ Emergency CAB approval
→ Implement
→ Validate recovery
→ Mandatory review
→ Close
```

## Alert-to-Change Rule

An alert creates an Incident first. A Change is created only when:

1. The Incident exists.
2. The alert is recurring or a Problem already exists.
3. The Problem has a documented cause/workaround.
4. The remediation is explicitly marked as Standard or Normal, or an authorized Emergency Change is created manually by Emergency CAB for an active P1.

```text
Alert → Incident → Problem → Known Error → Standard/Normal Change
P1 outage → Incident → Authorized Emergency Change → PIR
```

## Change Closure Criteria

- Implementation completed.
- Validation plan passed.
- Prometheus alert resolved.
- SLO/SLA returned to target.
- Related Incident and Problem updated.
- Backout was not required, or backout evidence is documented.
- CAB/post-implementation review completed.

## Scheduling and Conflict Controls

Before approval, check the ServiceNow change calendar for:

- Conflicting changes on the same CI.
- Blackout or freeze periods.
- Dependency changes to Kafka, MySQL, MongoDB, Kubernetes, or the API Gateway.
- Required communication windows.
- Sufficient rollback time before the maintenance window ends.

## Post-Implementation Review Template

| Field | Evidence |
|---|---|
| Expected result | Backlog below 50 and alert resolved |
| Actual result | Observed Prometheus/Grafana values |
| Metrics before/after | Latency, errors, backlog, Kafka lag |
| Incident impact | Related Incident numbers and duration |
| Backout used | Yes/No and reason |
| Customer impact | Users/workflows affected |
| Follow-up action | Preventive task and owner |
| Closure authority | Change Manager/CAB decision |
