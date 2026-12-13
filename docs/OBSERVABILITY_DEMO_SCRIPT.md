# Observability and SRE Demonstration Script

## Demonstration objective

This presentation demonstrates how the Employee Onboarding Platform observes a real employee-creation transaction through:

- Metrics with OpenTelemetry, Prometheus and Grafana
- Distributed traces with OpenTelemetry, Jaeger and Grafana
- Operational logs with OpenTelemetry, Loki and Grafana
- Full-text log investigation with Elasticsearch and Kibana
- Reliability validation with Kubernetes, Prometheus alerts, Alertmanager and Ansible

The supporting visual is [observability-architecture.html](observability-architecture.html).

---

# Seven-minute presentation script

## 0:00–0:40 — Open with the architecture

> This platform already runs on Jenkins, Docker Hub and Kubernetes. The observability layer is added around that existing runtime rather than replacing it.
>
> Every service emits telemetry through OpenTelemetry. The OpenTelemetry Collector is the central telemetry gateway. It receives metrics, traces and logs, processes them, and routes each signal to the correct backend.
>
> Prometheus stores metrics, Jaeger stores traces, Loki stores operational logs, and Elasticsearch with Kibana provides full-text log investigation. Grafana gives one operational view across metrics, logs and traces.

Show the first diagram section:

```text
Application workloads
        ↓ OTLP / container logs
OpenTelemetry Collector
        ├── Metrics → Prometheus → Grafana
        ├── Traces  → Jaeger → Grafana
        ├── Logs    → Loki → Grafana
        └── Logs    → Elasticsearch → Kibana
```

## 0:40–1:20 — Show the Kubernetes runtime

> The application runs in the `eop` namespace inside the `kind-eop-kind` cluster. The observability components run separately in the `observability` namespace.
>
> Deployments manage stateless services such as auth, employee, workflow, API Gateway, Eureka, Config Server, audit and client. StatefulSets manage MySQL and MongoDB because they require stable identity and persistent storage. Kafka runs as the event backbone.

Run or show:

```bash
kubectl get pods -n eop
kubectl get pods -n observability
```

State the expected result:

```text
Application pods:   1/1 Running
Observability pods: 1/1 Running
```

## 1:20–2:00 — Explain the OpenTelemetry role

> OpenTelemetry is not another dashboard. It is the common instrumentation and transport layer.
>
> The Java services use the OpenTelemetry Java agent. The Node.js audit service uses the OpenTelemetry Node SDK. The applications export OTLP data to the Collector at port 4318 over HTTP/protobuf or 4317 over gRPC.
>
> This prevents every application from needing separate Prometheus, Jaeger, Loki and Elasticsearch integrations. The application emits one standard telemetry format, and the Collector handles backend routing.

The Collector responsibilities are:

1. Receive OTLP telemetry.
2. Read Kubernetes container logs through filelog receivers.
3. Add resource and service labels.
4. Apply memory limiting and batching.
5. Export metrics to Prometheus.
6. Export traces to Jaeger.
7. Export logs to Loki and Elasticsearch.

## 2:00–2:45 — Demonstrate metrics and Grafana

Open Grafana:

```bash
kubectl -n observability port-forward svc/grafana 13001:3000
```

Open:

```text
http://localhost:13001
```

Navigate to:

```text
Dashboards → Employee Onboarding Platform → EOP Golden Signals and Service Deep Dive
```

Say:

> The dashboard is organized around the four golden signals: traffic, errors, latency and saturation. The Service selector allows the same dashboard to inspect each Java microservice independently.

Use these PromQL queries in Prometheus or Grafana Explore:

### Prove application telemetry exists

```promql
count by (exported_job) (
  http_server_request_duration_seconds_count
)
```

### Request rate

```promql
sum by (exported_job) (
  rate(http_server_request_duration_seconds_count[5m])
)
```

### HTTP 5xx error rate

```promql
100 *
sum by (exported_job) (
  rate(http_server_request_duration_seconds_count{
    http_response_status_code=~"5.."
  }[5m])
)
/
clamp_min(
  sum by (exported_job) (
    rate(http_server_request_duration_seconds_count[5m])
  ),
  1e-9
)
```

### p95 latency

```promql
histogram_quantile(
  0.95,
  sum by (le, exported_job) (
    rate(http_server_request_duration_seconds_bucket[5m])
  )
)
```

### JVM memory

```promql
sum by (exported_job) (jvm_memory_used_bytes)
```

Clarify:

> The `up` query only shows Prometheus scrape targets. In this architecture, applications send metrics through OTLP to the Collector, so application telemetry is demonstrated with `http_server_request_duration_seconds_count` grouped by `exported_job`.

## 2:45–3:35 — Demonstrate one distributed trace

Open Jaeger:

```bash
kubectl -n observability port-forward svc/jaeger 16686:16686
```

Open:

```text
http://localhost:16686
```

Perform an employee-creation operation in the application and search for:

```text
api-gateway
employee-service
auth-service
audit-service
```

Say:

> This trace represents one business request across multiple services. The gateway receives the request, employee-service creates the employee, auth-service provisions the login, Kafka carries asynchronous events, and audit-service stores the audit and notification data in MongoDB.
>
> A trace is different from a log. A trace describes the complete request journey. Each operation within that journey is a span. Trace IDs allow related logs and spans to be correlated.

Expected conceptual path:

```text
API Gateway
  → employee-service
  → auth-service
  → MySQL
  → Kafka
  → audit-service
  → MongoDB
```

## 3:35–4:30 — Demonstrate Loki and Kibana logs

### Loki in Grafana

In Grafana:

```text
Explore → Loki
```

Show all Kubernetes application logs:

```logql
{job="eop-kubernetes"}
```

Show one service:

```logql
{job="eop-kubernetes", service_name="auth-service"}
```

Show errors:

```logql
{job="eop-kubernetes"} |~ "(?i)(error|exception|failed)"
```

Say:

> Loki is optimized for operational log viewing using labels. It is lightweight and works well for live service troubleshooting in Grafana.

### Kibana and Elasticsearch

Open Kibana:

```bash
kubectl -n observability port-forward svc/kibana 5601:5601
```

Open:

```text
http://localhost:5601
```

Use the Elasticsearch data view:

```text
eop-logs*
```

Say:

> Elasticsearch receives the same normalized log stream through the Collector. Kibana is used when I need full-text search, field filtering and deeper investigation across stored logs. Loki is the fast operational view; Kibana is the search and investigation view.

Do not display employee temporary passwords or credential-email contents during the presentation.

## 4:30–5:15 — Explain SLI, SLO, SLA and error budget

Say:

> An SLI is what we measure. An SLO is the internal reliability target. An SLA is the external promise made to customers or users.

Example:

```text
SLI: successful HTTP requests / total HTTP requests
SLO: 99% availability
SLA: an external contractual commitment, if one exists
```

For this demonstration:

```text
Availability SLO: 99%
p95 API latency: below 500 ms
Employee creation success: 99%
Notification processing success: 99%
```

Explain error budget:

```text
Error budget = 100% - SLO target
99% SLO → 1% error budget
```

For a 30-day month:

```text
43,200 total minutes × 1% = 432 minutes of allowed unavailability
```

Say:

> If the error budget is healthy, the team can continue feature delivery. If the budget is nearly exhausted, reliability work and safer releases take priority.

The project documents these SLO and error-budget concepts. Long-window burn-rate recording rules and external alert destinations are production extensions rather than fully configured local-demo features.

## 5:15–6:10 — Demonstrate SRE automation and alerts

Open Prometheus alerts:

```text
http://localhost:19090/alerts
```

Explain the implemented alert categories:

| Alert | Purpose |
|---|---|
| `ObservabilityTargetDown` | Detects a Prometheus scrape target that is unavailable |
| `HighHttp5xxRate` | Detects excessive server-side HTTP failures |
| `HighHttpP95Latency` | Detects sustained p95 latency above 500 ms |
| `CollectorMemoryPressure` | Detects high OTEL Collector memory usage |

Alert flow:

```text
Prometheus evaluates PromQL rules
        ↓
Condition remains true for the configured duration
        ↓
Alert becomes firing
        ↓
Alertmanager groups and routes the alert
```

Open Alertmanager:

```bash
kubectl -n observability port-forward svc/alertmanager 9093:9093
```

Open:

```text
http://localhost:9093
```

Be clear:

> Alertmanager routing is configured for this local demonstration. Corporate Slack, email or webhook receivers require environment-specific credentials and are intentionally not committed to the repository.

## 6:10–7:00 — Close with Ansible and the reliability loop

Run:

```bash
ansible-playbook \
  -i ansible/inventory.ini \
  ansible/health-check.yml
```

Then:

```bash
ansible-playbook \
  -i ansible/inventory.ini \
  ansible/observability-health-check.yml
```

Say:

> Jenkins builds, tests, scans, pushes and deploys. Kubernetes runs the workloads and self-heals failed pods. OpenTelemetry collects the three telemetry signals. Prometheus and Alertmanager evaluate reliability conditions. Ansible independently validates the cluster without changing it.
>
> The result is a closed operational loop: deploy safely, observe behavior, detect reliability issues, investigate with traces and logs, and verify the final state independently.

Finish with:

```text
Jenkins → Docker Hub → Kubernetes
Kubernetes → OpenTelemetry Collector
Collector → Prometheus / Jaeger / Loki / Elasticsearch
Grafana + Kibana → operational visibility
Ansible → read-only SRE validation
```

---

# Panel question preparation

## What is observability?

Observability is the ability to understand the internal state of a system from its external outputs:

- Metrics show trends and measurements.
- Logs show discrete events and context.
- Traces show request journeys across service boundaries.

Monitoring usually tells us that something is wrong. Observability helps explain why.

## What is OpenTelemetry?

OpenTelemetry is the open standard and instrumentation layer used here to collect and transport metrics, logs and traces.

It does not replace Prometheus, Grafana, Jaeger or Loki. It connects applications to those backends through a common OTLP format.

```text
Application instrumentation → OTLP → Collector → backend-specific exporters
```

## Why use an OTEL Collector?

The Collector provides a central place for:

- Receiving OTLP data
- Batching telemetry
- Memory limiting
- Adding resource labels
- Reading Kubernetes container logs
- Routing each signal to multiple backends
- Avoiding backend-specific code in every microservice

## What are golden signals?

The four golden signals are:

| Signal | Meaning | Example in this project |
|---|---|---|
| Traffic | How much work the service receives | HTTP requests per second |
| Errors | How much work fails | HTTP 5xx percentage |
| Latency | How long requests take | p50, p95 and p99 |
| Saturation | How close the service is to capacity | JVM memory, CPU, threads, Kafka load |

## What do p50, p95 and p99 mean?

They are percentile latency values.

```text
p50 = median latency
p95 = 95% of requests are at or below this latency
p99 = 99% of requests are at or below this latency
```

Example:

```text
p95 = 450 ms
```

This means 95% of measured requests completed in 450 ms or less. The slowest 5% took longer.

Why p95/p99 matter:

- p50 can look healthy while a small group of users experiences severe delays.
- p95 represents a high-end normal user experience.
- p99 exposes tail latency and dependency problems.

## Why do metrics stop when the application is idle?

Request counters and traces change only when requests occur. A rate query such as:

```promql
rate(http_server_request_duration_seconds_count[5m])
```

requires recent request samples. If no traffic arrives, the rate becomes zero or may appear as a gap depending on the dashboard transformation.

This is different from a broken service. Generate controlled traffic for the demonstration.

## Why does Prometheus `up` show only two targets?

`up` represents scrape targets. This project scrapes:

```text
otel-collector:8889
prometheus:9090
```

Applications export OTLP metrics to the Collector rather than exposing individual Prometheus scrape endpoints.

Use this to prove application telemetry:

```promql
count by (exported_job) (
  http_server_request_duration_seconds_count
)
```

## What is a trace?

A trace is the complete journey of one request. It contains spans representing operations such as:

```text
Gateway route
  → Feign call
  → database query
  → Kafka publish
  → audit consumer
  → MongoDB write
```

A trace answers:

> Which services did this request touch, and where did time or failure occur?

## What are logs in Loki versus Elasticsearch?

### Loki

- Label-oriented log storage
- Fast operational queries
- Natural Grafana integration
- Good for live service views

### Elasticsearch/Kibana

- Full-text indexing
- Field-based investigation
- Rich search and filtering
- Better for forensic or compliance-style analysis

Both receive logs through OTEL in this architecture.

## What is an SLI?

An SLI is the measured indicator of service behavior.

Examples:

```text
successful requests / total requests
p95 request latency
notification events processed successfully / total notifications
```

## What is an SLO?

An SLO is the internal target for an SLI.

Example:

```text
99% availability
95% of requests under 500 ms
99% notification processing success
```

## What is an SLA?

An SLA is an external agreement or commitment with users or customers.

```text
SLI = measurement
SLO = internal engineering target
SLA = external promise
```

This local project demonstrates SLI/SLO concepts but does not create a contractual SLA.

## What is an error budget?

```text
Error budget = 100% - SLO target
```

For a 99% availability SLO:

```text
Error budget = 1%
```

The error budget helps balance reliability work against feature delivery.

## What does Ansible do here?

Ansible is deliberately read-only. It verifies:

- Kubernetes context
- Node readiness
- Pod phase
- Container readiness
- Observability workload status
- Common failure states

It does not deploy, restart, scale or repair workloads.

Expected result:

```text
changed=0
failed=0
```

## What does Kubernetes automate?

Kubernetes provides:

- Readiness-based traffic routing
- Liveness-based restarts
- Startup-probe protection for slow Spring Boot services
- Deployment rolling updates
- Replica replacement
- Stateful database identity
- PersistentVolumeClaim-backed data retention

## What does Jenkins automate?

Jenkins provides:

```text
Checkout → Gitleaks → compile → test → Docker build
→ Docker Hub push → Kubernetes apply → rollout verification
```

The pipeline stops before deployment if scanning, tests or image building fail.

## What is implemented versus planned?

Implemented:

- OTEL metrics, traces and logs transport
- Prometheus and Grafana dashboards
- Jaeger traces
- Loki logs
- Elasticsearch/Kibana search path
- Prometheus alert rules
- Alertmanager
- Kubernetes probes and rollout checks
- Read-only Ansible health checks
- SLI candidates and documented SLO/error-budget targets

Production extensions:

- Long-window burn-rate recording rules
- External Slack/email/webhook receivers
- Automatic remediation through Ansible
- Horizontal Pod Autoscaling
- Browser RUM instrumentation for the client

---

# Final one-sentence summary

> This platform uses OpenTelemetry as a common telemetry pipeline, Prometheus/Grafana for service health and golden signals, Jaeger for distributed request traces, Loki and Elasticsearch/Kibana for logs, Kubernetes and Jenkins for safe operation and rollout control, and Ansible for independent read-only SRE validation.
