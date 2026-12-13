# EOP Alert → ITSM Demo Guide

## 1. Prerequisites

1. Run `eop_configuration_background.js` in ServiceNow Zurich.
2. Set passwords for the demo users created by the configuration script.
3. Verify the `u_eop_alert_event` table exists.
4. Confirm `EOP ITSM Capstone` is the active Update Set for configuration changes.
5. Start the observability stack from WSL.

```bash
docker compose -f observability/docker-compose.observability.yml up -d --build
```

Check the bridge and exporter:

```bash
curl http://localhost:5005/health
curl http://localhost:9109/health
```

## 2. Alert Path

```text
Synthetic exporter
  → Prometheus scrape
  → Prometheus alert rule
  → Alertmanager grouping/repeat
  → ITSM bridge webhook
  → ServiceNow Incident
```

The bridge maps:

- Alert priority to impact/urgency.
- `service_name` to EOP business service.
- Service name to CMDB CI.
- Service name to assignment group.
- Alert fingerprint to `u_eop_alert_event.u_alert_key`.
- Alert start/resolution to incident work notes and state.

## 3. P1–P4 Demonstration

Run each scenario from WSL. Keep the scenario active long enough for Prometheus and Alertmanager to evaluate it.

### P1 — Service down

```bash
python tools/itsm_scenario_runner.py --scenario p1-service-down --duration 45 --reset
```

Expected:

```text
EOPDemoServiceDown
→ P1 Incident
→ EOP Workflow Service CI
→ EOP Platform Engineering/Application Support
```

### P2 — HTTP 500 rate

```bash
python tools/itsm_scenario_runner.py --scenario p2-http-500 --duration 45 --reset
```

Expected:

```text
EOPDemoHttp500Rate
→ P2 Incident
```

### P3 — High latency

```bash
python tools/itsm_scenario_runner.py --scenario p3-high-latency --duration 45 --reset
```

Expected:

```text
EOPDemoHighLatency
→ P3 Incident
```

### P4 — Workflow backlog

```bash
python tools/itsm_scenario_runner.py --scenario p4-workflow-backlog --duration 45 --reset
```

Expected:

```text
EOPDemoWorkflowBacklog
→ P4 Incident
```

## 4. Recurring Alert → Problem → Known Error

Use the backlog scenario and leave it active for multiple Alertmanager repeat intervals:

```bash
python tools/itsm_scenario_runner.py --scenario p4-workflow-backlog --duration 70 --reset
```

The demo Alertmanager configuration repeats grouped alerts every 15 seconds. After three firing notifications for the same fingerprint:

```text
One correlated Incident
→ recurrence count reaches 3
→ Problem is created or associated
→ Problem.known_error = true
→ root cause and workaround are recorded
```

Open ServiceNow:

```text
All → Problem → Open
```

Find:

```text
EOP recurring alert: EOPDemoWorkflowBacklog
```

### Problem lifecycle

1. **Open** — confirm the recurring incidents and affected CI.
2. **Assess** — assign EOP Problem Management and define impact.
3. **Root cause analysis** — document timeline, five whys, evidence, and contributing factors.
4. **Known Error** — set the built-in Known Error field to true and document the confirmed cause/workaround.
5. **Change required** — link the remediation Change Request.
6. **Resolved** — validate the permanent fix and record metrics evidence.
7. **Closed** — close only after the related Incident and Change are complete.

## 5. RCA Template

Record these sections on the Problem:

- Problem statement
- Affected service and CI
- Related Incident numbers
- Detection alert and PromQL
- Customer/business impact
- Timeline
- Five whys
- Confirmed root cause
- Contributing factors
- Workaround
- Permanent fix
- Validation metrics
- Related Change Request
- Prevention actions

## 6. Problem → Change Demonstration

The `EOPDemoChangeCandidate` alert is emitted when the synthetic workflow backlog exceeds 80. It is labeled as a Normal Change candidate.

Run:

```bash
python tools/itsm_scenario_runner.py --scenario change-candidate --duration 70 --reset
```

Expected lifecycle:

```text
Repeated Incident
→ Problem with Known Error
→ Normal Change candidate
→ CAB approval
→ implementation
→ post-implementation review
```

The bridge creates a Standard or Normal Change only after a Problem exists and the alert carries `itsm_change=true`. It never creates an Emergency Change automatically.

## 7. Change RFC Completion

For a Normal Change, complete these fields:

- Short description
- Related Problem
- Related Incident
- Business justification
- Risk and impact analysis
- Implementation plan
- Test/validation plan
- Backout plan
- Maintenance window
- Assignment group
- CAB approval

For a Standard Change, verify that the request matches an approved repeatable model before implementation.

## 8. Evidence to Capture

For each scenario capture:

1. Synthetic exporter scenario response.
2. Prometheus alert in `Firing` state.
3. Alertmanager grouped notification.
4. Bridge health/log entry.
5. ServiceNow Incident with priority, service, CI, assignment group, and SLA.
6. Alert Event record and recurrence count.
7. Problem with related incidents and RCA.
8. Problem Known Error field and workaround.
9. Change Request with linked Problem/Incident and approvals.
10. Prometheus/Grafana recovery and ServiceNow resolution work note.

## 9. Recovery

If a scenario was run without `--reset`, reset it manually:

```bash
curl -X POST http://localhost:9109/reset
```

Wait for the alert to resolve, then verify that the Incident receives a recovery work note and moves toward Resolved.
