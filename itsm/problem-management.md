# Problem Management — Employee Onboarding Platform

## Purpose
Problem Management identifies and removes the underlying cause of recurring Incidents. Incident Management restores service; Problem Management prevents recurrence.

## Problem Creation Rule

The bridge creates or associates a Problem when the same Alertmanager fingerprint reaches three firing notifications within the configured recurrence window. The alert event record stores the fingerprint, Incident number, Problem number, and recurrence count.

```text
Repeated alert
→ One correlated Incident
→ Recurrence count reaches 3
→ Problem
→ RCA
→ Known Error/workaround
→ Change Request
```

## Known Error

Use the standard ServiceNow Problem field:

```text
Problem.known_error = true
```

Do not create a duplicate Known Error table. Record the confirmed cause and workaround directly on the Problem. A Knowledge Article may be published when support teams need a searchable procedure.

## Problem Lifecycle

```text
Open
→ Assess
→ Root Cause Analysis
→ Known Error / workaround
→ Change required
→ Resolved
→ Closed
```

State labels vary by Zurich configuration. Use the closest available state and document the state transition in work notes.

## RCA Template

### Problem statement

Describe the recurring service behavior and the affected EOP capability.

```text
Onboarding workflow processing capacity is insufficient during request bursts,
causing pending tasks to exceed the accepted operating threshold.
```

### Business impact

Record:

- Number of affected onboarding workflows
- Affected departments or users
- Start and end time
- Onboarding/access functions unavailable
- Whether a workaround existed
- SLO/SLA impact

### Detection

Record:

- Prometheus alert name
- PromQL expression
- First firing timestamp
- Alertmanager fingerprint
- Related Incident numbers
- Affected business service
- Affected CI
- Grafana dashboard/panel

### Timeline

```text
10:00       Alert entered Pending
10:00:10    Alert entered Firing
10:00:20    Incident created
10:00:35    Support acknowledged Incident
10:01:00    Problem opened
10:05:00    Workaround applied
10:10:00    Queue returned to normal
```

### Five Whys

1. Why did the workflow backlog grow?
2. Why could consumers not process the burst rate?
3. Why was consumer capacity insufficient?
4. Why was autoscaling or capacity planning not triggered?
5. Why did monitoring/process controls not prevent recurrence?

### Root cause

```text
Workflow consumers process events below the onboarding burst rate.
```

### Contributing factors

```text
- Consumer capacity was not sized for burst traffic.
- No effective backlog autoscaling threshold existed.
- Alert routing did not previously create a Problem after recurrence.
- The runbook did not specify a capacity remediation.
```

### Workaround

```text
Throttle incoming onboarding requests and temporarily increase workflow
consumer capacity while the permanent remediation is prepared.
```

### Permanent fix

Document the code, configuration, capacity, or infrastructure change required. Link the Change Request.

### Validation

Record before/after evidence:

- Workflow backlog
- API p95 latency
- HTTP error rate
- Kafka lag
- Employee/onboarding completion rate
- Alert resolution timestamp

## Linking Records

The Problem should link:

- All related Incidents
- Affected business service
- Affected CI
- Alert Event record
- Known Error status
- Related Change Request

## Demo Known Error

**Problem:** EOP recurring alert: EOPDemoWorkflowBacklog

**Confirmed cause:** Workflow consumers process fewer events than the onboarding burst rate.

**Workaround:** Throttle synthetic load and scale workflow consumers.

**Known Error:** Set `Known error = true` on the Problem and record the cause/workaround in the Problem fields and work notes.

**Permanent fix:** Increase consumer capacity and add a validated autoscaling threshold through a Normal Change.

## Problem Prioritization and Ownership

| Trigger | Priority | Owner | Target RCA date | Review cadence |
|---|---|---|---|---|
| Three P1/P2 alerts or repeated outage | High | EOP Problem Management + Platform Engineering | 1 business day | Daily until mitigated |
| Three P3 alerts | Medium | EOP Problem Management + Application Support | 3 business days | Twice weekly |
| Three P4 alerts or recurring request issue | Low | EOP Problem Management | 5 business days | Weekly |

## Structured RCA Record

| Field | Required evidence | Example |
|---|---|---|
| Problem statement | User/service impact | Workflow backlog delayed onboarding |
| Detection | Alert name and PromQL | `EOPDemoWorkflowBacklog` |
| Related Incidents | Incident numbers | INC0010053, INC0010055 |
| Timeline | Alert, response, mitigation, recovery | UTC timestamps in work notes |
| Symptoms | Metrics/logs/traces | Backlog > 50; Kafka lag increased |
| Proximate cause | Immediate technical failure | Consumers below burst rate |
| Root cause | Underlying design/process issue | Capacity not sized for peak demand |
| Contributing factors | Supporting conditions | Missing autoscaling threshold |
| Workaround | Safe temporary action | Throttle load and scale consumers |
| Known Error | Cause/workaround confirmed | `known_error = true` |
| Permanent fix | Approved remediation | CHG#### |
| Validation | Before/after metrics | Backlog < 50 for 15 minutes |
| Prevention | Prevent recurrence | Capacity test and alert update |

## Corrective Action Register

| Action | Type | Owner | Due date | Change | Status | Evidence |
|---|---|---|---|---|---|---|
| Increase workflow consumer capacity | Technical | Platform Engineering | Date | CHG#### | Open | Deployment and metrics |
| Add backlog autoscaling threshold | Preventive | Application Support | Date | CHG#### | Open | Prometheus rule |
| Update workflow runbook | Process | Problem Manager | Date | TASK#### | Open | Runbook link |

## Problem Closure Criteria

Close only when:

- RCA is complete and approved.
- Related Incidents are resolved.
- Known Error cause/workaround is documented.
- Permanent Change is implemented and validated.
- Alert remains resolved through the observation window.
- SLO/SLA metrics meet target.
- Corrective actions have owners and dates.
- A PIR is complete when required.

## Prevention and Knowledge Management

Publish a Knowledge Article for repeatable workarounds. Update the operational runbook, alert threshold, dashboard, test coverage, capacity model, or autoscaling policy as appropriate. Assign each prevention action to an owner with a due date.
