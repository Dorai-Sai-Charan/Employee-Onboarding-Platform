# Observability Implementation Plan

## 1. Purpose and evaluation alignment

This plan adds metrics, logs, traces, dashboards, SLOs, error budgets, health checks, and alerting to the Employee Onboarding and Access Provisioning Platform without replacing the existing Jenkins, Docker, Kubernetes, or Ansible responsibilities.

It is designed to satisfy the evaluation expectations:

| Evaluation expectation | Planned evidence |
|---|---|
| Prometheus metrics and custom SLIs | Application and platform metrics, Prometheus scrape configuration, custom business counters and latency histograms |
| Grafana dashboards | Golden-signals dashboard, business onboarding dashboard, infrastructure dashboard, trace/log links |
| SLO/SLI definitions | Availability, latency, error-rate, and onboarding-event-delivery SLOs |
| Error budgets | PromQL burn-rate calculations and alert rules |
| Health checks and alerting | Kubernetes probes, Ansible health check, Prometheus alert rules, Alertmanager routing |
| Working Docker Compose stack | Separate local observability Compose stack with OTEL Collector, Prometheus, Grafana, Jaeger, Loki, Elasticsearch, and Kibana |
| Debugging ability | Trace-to-log correlation, repeatable load generation, failure injection, runbooks, and validation commands |

## 2. Current-state constraints

The application currently runs in a single-node `kind-eop-kind` cluster in namespace `eop` with:

- Java Spring Boot services: `auth-service`, `employee-service`, `workflow-service`, `eureka-server`, `config-server`, and `api-gateway`.
- Node.js services: `audit-service` and the frontend build served by Nginx.
- MySQL, MongoDB, and Kafka.
- Jenkins for build/test/image/deployment automation.
- Ansible for a read-only Kubernetes health check.
- Existing Spring Boot Actuator health and metrics exposure in the Java configuration.

The observability implementation must not expose credentials, temporary passwords, JWTs, database passwords, or gateway secrets as labels or log fields.

## 3. Target architecture

```mermaid
flowchart LR
    subgraph Apps[Application workloads in namespace eop]
        Java[Spring Boot services\nOTEL Java agent + Micrometer]
        Node[Node.js audit-service\nOTEL Node SDK]
        K8s[Kubernetes/container logs\nstdout/stderr]
    end

    Java -->|OTLP gRPC/HTTP\nmetrics, traces, logs| Collector[OpenTelemetry Collector\nreceivers/processors/exporters]
    Node -->|OTLP gRPC/HTTP\nmetrics, traces, logs| Collector
    K8s -->|OTEL filelog receiver| Collector

    Collector -->|Prometheus exporter\n/metrics| Prom[Prometheus]
    Collector -->|OTLP| Jaeger[Jaeger]
    Collector -->|Loki exporter| Loki[Loki]
    Collector -->|Elasticsearch exporter| ES[Elasticsearch]

    Prom --> Grafana[Grafana\nmetrics + logs + traces]
    Loki --> Grafana
    Jaeger --> Grafana
    ES --> Kibana[Kibana\nfull-text log search]

    Prom --> Alert[Alertmanager\nSLO/error-budget alerts]
    Alert --> Notify[Webhook/email/Slack adapter]
```

### Design decision

OpenTelemetry is the collection and transport standard for all three signals:

- **Metrics:** applications export OTLP metrics to the Collector; the Collector exposes a Prometheus scrape endpoint.
- **Traces:** applications export OTLP traces to the Collector; the Collector exports OTLP to Jaeger.
- **Logs:** the Collector receives application/container logs through `filelog` and/or OTLP and exports the same normalized records to Loki and Elasticsearch.

Grafana is the unified operational view for Prometheus, Loki, and Jaeger. Kibana remains available for Elasticsearch full-text search, compliance-style investigation, and log retention use cases.

## 4. Repository changes planned

Create an isolated observability area so the application manifests remain understandable:

```text
observability/
├── docker-compose.observability.yml
├── otel-collector/
│   └── otel-collector-config.yml
├── prometheus/
│   ├── prometheus.yml
│   ├── alerts.yml
│   └── recording-rules.yml
├── grafana/
│   ├── provisioning/
│   │   ├── datasources/
│   │   └── dashboards/
│   └── dashboards/
├── loki/
│   └── loki-config.yml
├── elasticsearch/
│   └── README.md
├── kibana/
│   └── README.md
├── jaeger/
│   └── README.md
└── README.md

platform/observability/
├── namespace.yaml
├── otel-collector-configmap.yaml
├── otel-collector-daemonset.yaml
├── otel-collector-deployment.yaml
├── prometheus.yaml
├── grafana.yaml
├── jaeger.yaml
├── loki.yaml
├── elasticsearch.yaml
├── kibana.yaml
├── service-monitors.yaml
└── alert-rules.yaml
```

Do not commit passwords, SMTP credentials, Elasticsearch credentials, or Grafana admin secrets. Use Kubernetes Secrets and `.env` files excluded by Git for local development.

## 5. Phase 0 — Baseline and contracts

### Tasks

1. Record the current pod, service, deployment, StatefulSet, PVC, and node health.
2. Run the existing Ansible check and save its output as a baseline in the issue/PR, not as a generated repository artifact.
3. Define stable resource attributes:
   - `service.name`
   - `service.version`
   - `deployment.environment`
   - `k8s.namespace.name`
   - `k8s.pod.name`
   - `k8s.node.name`
4. Define a privacy policy:
   - Never record passwords, JWTs, access tokens, request bodies containing credentials, or email temporary passwords.
   - Never use `user_id`, `email`, or employee identifiers as unbounded metric labels.
   - Use route templates, role categories, status classes, and bounded event types.
5. Add a correlation convention:
   - `trace_id` and `span_id` in structured logs.
   - `trace_id` preserved across API Gateway, Feign, Kafka headers, and audit processing where asynchronous correlation is supported.

### Acceptance criteria

- Existing application behavior is unchanged.
- All observability endpoints and exporters have documented ports and security boundaries.
- The health baseline passes before instrumentation work begins.

## 6. Phase 1 — OpenTelemetry Collector

### Collector responsibilities

Configure receivers:

```yaml
receivers:
  otlp:
    protocols:
      grpc:
        endpoint: 0.0.0.0:4317
      http:
        endpoint: 0.0.0.0:4318
  filelog:
    include:
      - /var/log/pods/*/*/*.log
    include_file_name: false
    include_file_path: true
    start_at: end
    operators:
      - type: container
        id: container-parser
```

Configure common processors:

```yaml
processors:
  memory_limiter:
    check_interval: 1s
    limit_percentage: 80
    spike_limit_percentage: 15
  batch:
    timeout: 5s
    send_batch_size: 512
  resource:
    attributes:
      - key: deployment.environment
        value: local
        action: upsert
```

Configure exporters:

- `prometheus` exporter on `:8889` for Prometheus scraping.
- `otlp/jaeger` exporter to Jaeger OTLP gRPC.
- `loki` exporter to Loki `/loki/api/v1/push`.
- `elasticsearch` exporter to Elasticsearch for Kibana.
- `debug` exporter only in development and with sampled output.

Configure three pipelines:

```yaml
service:
  pipelines:
    metrics:
      receivers: [otlp]
      processors: [memory_limiter, resource, batch]
      exporters: [prometheus]
    traces:
      receivers: [otlp]
      processors: [memory_limiter, resource, batch]
      exporters: [otlp/jaeger]
    logs:
      receivers: [otlp, filelog]
      processors: [memory_limiter, resource, batch]
      exporters: [loki, elasticsearch]
```

The exact exporter names and compatibility must be pinned to a tested `otel/opentelemetry-collector-contrib` version. Do not use `latest` in the final stack.

### Kubernetes placement

- Use a Collector **Deployment** for OTLP application traffic.
- Use a Collector **DaemonSet** with host log mounts for node/container logs.
- Use separate Services for OTLP gRPC `4317`, OTLP HTTP `4318`, and Prometheus exporter `8889`.
- Add resource requests/limits and a health probe for the Collector.

## 7. Phase 2 — Instrument the applications with OTEL

### Java services

Use the OpenTelemetry Java agent for standard automatic instrumentation:

- HTTP server/client calls
- Spring MVC/WebFlux where applicable
- JDBC/MySQL
- Kafka producers/consumers
- Feign/Apache HTTP clients
- Runtime/JVM metrics

Add the agent to the runtime image or mount it through an observability image strategy. Configure each Deployment with:

```text
OTEL_SERVICE_NAME=auth-service
OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-collector:4317
OTEL_EXPORTER_OTLP_PROTOCOL=grpc
OTEL_TRACES_EXPORTER=otlp
OTEL_METRICS_EXPORTER=otlp
OTEL_LOGS_EXPORTER=otlp
OTEL_RESOURCE_ATTRIBUTES=service.version=<image-tag>,deployment.environment=local
```

Use Spring Actuator/Micrometer for explicit custom metrics and retain `/actuator/health` for Kubernetes probes. Avoid adding high-cardinality labels.

### Node.js audit-service

Follow the training reference pattern from:

```text
10-observability/lab-03-opentelemetry/order-service/src/telemetry.js
```

Create a small `audit-service/src/config/telemetry.js` that starts before Express, Mongoose, KafkaJS, and Eureka modules. Use:

- `@opentelemetry/sdk-node`
- Node auto-instrumentations
- OTLP trace, metric, and log exporters
- Resource attributes with the service name and version
- Graceful SDK shutdown on `SIGTERM`

Start telemetry before loading instrumented libraries so instrumentation hooks are registered reliably.

### Custom application SLIs

Add bounded metrics such as:

```text
http_server_request_duration_seconds
http_server_requests_total
employee_creation_total{status}
credential_event_publish_total{status}
credential_event_consume_total{status}
credential_event_processing_duration_seconds
kafka_publish_failures_total{topic}
kafka_consumer_lag
onboarding_completion_updates_total{status}
```

Do not expose employee email, user ID, password, JWT, or request payload values as metric labels.

## 8. Phase 3 — Prometheus metrics and recording rules

Prometheus scrapes the Collector endpoint:

```yaml
scrape_configs:
  - job_name: otel-collector
    static_configs:
      - targets: [otel-collector.observability.svc.cluster.local:8889]
```

Also scrape Kubernetes infrastructure metrics where available:

- kube-state-metrics
- node-exporter or cAdvisor-compatible metrics
- Kubernetes API/control-plane metrics when available in Kind

Create recording rules for dashboard and alert performance:

```promql
job:http_request_rate5m = sum by (service_name) (rate(http_server_requests_total[5m]))
job:http_error_rate5m = sum by (service_name) (rate(http_server_requests_total{status_class="5xx"}[5m])) / job:http_request_rate5m
job:http_latency_p95_5m = histogram_quantile(0.95, sum by (service_name, le) (rate(http_server_request_duration_seconds_bucket[5m])))
```

## 9. Phase 4 — Grafana dashboards

Provision data sources automatically:

| Data source | Purpose |
|---|---|
| Prometheus | Metrics, SLIs, SLOs, alerts |
| Loki | Kubernetes/application logs |
| Jaeger | Distributed traces |
| Elasticsearch | Optional full-text log investigation through Kibana; Grafana integration only if needed |

Create dashboards:

### Golden Signals dashboard

- Traffic: requests per second by service and route
- Errors: 4xx/5xx rate and Kafka processing failures
- Latency: p50, p95, p99 request and dependency latency
- Saturation: CPU, memory, JVM heap, pod restarts, Kafka consumer lag, PVC usage

### Onboarding business dashboard

- Employee creations per minute/hour
- Credential event publish and processing success rate
- Onboarding completion update rate
- Audit event processing rate
- Notification send success/failure rate
- Pending onboarding workflow count

### Dependency dashboard

- Eureka registration health
- Config Server health
- MySQL/MongoDB availability
- Kafka broker health and consumer lag
- API Gateway upstream failures

Add dashboard links from metrics panels to:

- Jaeger trace search filtered by `trace_id` or service
- Loki log query filtered by service, namespace, pod, and trace ID
- Kibana saved searches for structured error logs

## 10. Phase 5 — Jaeger traces

Jaeger receives OTLP traces from the Collector.

Instrument and verify these critical flows:

1. Login: client → API Gateway → auth-service → MySQL.
2. Employee creation: API Gateway → employee-service → auth-service → MySQL.
3. Credential event: employee-service → Kafka → audit-service → MongoDB/email.
4. Workflow update: workflow-service → Kafka → employee-service.

Trace requirements:

- Every service has a stable `service.name`.
- Trace context propagates through HTTP and Kafka headers.
- Sampling is configurable through `OTEL_TRACES_SAMPLER`.
- Development uses a higher sampling rate; production uses parent-based sampling with a controlled ratio.
- Passwords and tokens are removed from span attributes.

## 11. Phase 6 — Logging with Loki and Elasticsearch/Kibana

### Canonical log format

Use JSON logs with fields:

```json
{
  "timestamp": "2026-09-17T10:00:00Z",
  "level": "INFO",
  "service.name": "employee-service",
  "service.version": "build-tag",
  "deployment.environment": "local",
  "trace_id": "...",
  "span_id": "...",
  "event": "employee_created",
  "message": "Employee creation completed"
}
```

### Loki/Grafana path

- Collector `filelog` reads Kubernetes container stdout logs.
- Collector parses Docker/CRI log envelopes and JSON fields.
- Collector exports logs to Loki.
- Grafana queries Loki for operational troubleshooting.

### Elasticsearch/Kibana path

- Collector exports the same normalized log records to Elasticsearch.
- Kibana provides full-text search, field discovery, saved searches, and investigation workflows.
- Use Elasticsearch retention limits and a small local resource footprint for the Kind demo.

The training labs demonstrate separate approaches:

- `lab-02a-logging-elk`: Filebeat → Logstash → Elasticsearch/Kibana.
- `lab-02b-logging-loki`: Promtail → Loki → Grafana.
- `lab-03-opentelemetry`: OTLP Collector → Loki and Grafana.

For this project, prefer the OTEL Collector `filelog` path to avoid running both Promtail and Filebeat. Keep the lab agents as reference/fallback only.

## 12. Phase 7 — SLOs and error budgets

Define measurable SLOs for the demo environment. Example initial targets:

| SLO | Target | Window |
|---|---:|---|
| API availability for gateway-backed requests | 99.0% | 30 days |
| API p95 latency for normal requests | < 500 ms | 30 days |
| Employee creation success rate | 99.0% | 30 days |
| Credential event processing success | 99.0% within 60 seconds | 30 days |
| Audit event processing success | 99.0% within 60 seconds | 30 days |

Error budget formula:

```text
Error budget = 1 - SLO target
99.0% SLO → 1.0% error budget
```

Availability SLI example:

```promql
1 - (
  sum(rate(http_server_requests_total{status_class="5xx"}[30d]))
  /
  sum(rate(http_server_requests_total[30d]))
)
```

Latency SLI example:

```promql
sum(rate(http_server_request_duration_seconds_bucket{le="0.5"}[30d]))
/
sum(rate(http_server_request_duration_seconds_count[30d]))
```

Event processing SLI example:

```promql
sum(rate(credential_event_processed_total{status="success"}[30d]))
/
sum(rate(credential_event_processed_total[30d]))
```

For a local demo, use shorter windows such as 5m/1h for immediate feedback and document that production SLOs require longer windows and durable storage.

## 13. Phase 8 — Alerting

Prometheus alert rules should cover:

### Availability

- `ServiceDown` when a scrape target is unavailable.
- Pod readiness below the desired replica count.
- Kubernetes restart rate above threshold.

### Errors

- 5xx rate above 5% for 5 minutes.
- Employee creation failure rate above 1%.
- Kafka publish/consume failures.
- Notification failures.

### Latency

- API p95 above 500 ms for 5 minutes.
- Auth or employee Feign p95 above 1 second.
- Kafka event processing p95 above 60 seconds.

### Saturation

- CPU above 80% for 10 minutes.
- Memory above 80% for 10 minutes.
- JVM heap above 80%.
- PVC usage above 80%.
- Kafka consumer lag above a defined threshold.

Use Alertmanager for grouping, routing, repeat intervals, and resolved notifications. For the demo, route critical and warning alerts to a local webhook logger; document optional Slack/email receivers without committing credentials.

## 14. Docker Compose demonstration stack

Create `observability/docker-compose.observability.yml` based on the training reference:

```text
otel-collector
prometheus
grafana
jaeger
loki
elasticsearch
kibana
alertmanager
webhook-logger (demo only)
```

Recommended local ports:

| Component | Port |
|---|---:|
| Grafana | 3001 or 3000 |
| Prometheus | 9090 |
| Jaeger UI | 16686 |
| Loki | 3100 |
| Elasticsearch | 9200 |
| Kibana | 5601 |
| OTLP gRPC | 4317 |
| OTLP HTTP | 4318 |
| Alertmanager | 9093 |

Use named volumes for Prometheus, Grafana, Loki, Elasticsearch, and Jaeger where persistence is required. Use a Compose profile for Elasticsearch/Kibana because it consumes substantially more memory than the metrics/traces/logs core stack.

Validation:

```bash
docker compose -f observability/docker-compose.observability.yml up -d
curl http://localhost:9090/-/ready
curl http://localhost:3100/ready
curl http://localhost:9200/_cluster/health
curl http://localhost:16686
```

## 15. Kubernetes integration sequence

Implement in this order:

1. Deploy the `observability` namespace.
2. Deploy Jaeger, Loki, Elasticsearch, and Kibana with development resource limits.
3. Deploy the OTEL Collector Deployment and log DaemonSet.
4. Deploy Prometheus and Alertmanager.
5. Deploy Grafana with provisioned data sources.
6. Add OTEL configuration to one low-risk service, validate traces/metrics/logs.
7. Roll out instrumentation service by service.
8. Add custom SLIs and dashboards.
9. Add alert rules and error-budget panels.
10. Add Ansible checks for observability components and data-path health.

Do not restart the entire platform during the first rollout. Instrument one service, validate it, then continue.

## 16. Ansible integration

Extend the existing read-only check with an optional observability validation playbook:

```text
ansible/
├── inventory.ini
├── health-check.yml
└── observability-health-check.yml
```

Checks should be read-only:

- OTEL Collector pods are `Ready`.
- Prometheus, Grafana, Jaeger, Loki, Elasticsearch, Kibana, and Alertmanager Services have endpoints.
- Prometheus readiness endpoint responds.
- Loki readiness endpoint responds.
- Elasticsearch cluster health is reachable.
- Jaeger UI/API is reachable.
- Grafana data sources are provisioned.
- A sample metric, log, and trace can be queried.

Expected result:

```text
changed=0
failed=0
```

## 17. Jenkins integration strategy

Keep observability deployment separate from the application build until the stack is stable.

Recommended stages:

```text
Jenkins
  ├── Secret scan
  ├── Compile/test/lint
  ├── Docker build/push
  ├── Application rollout
  ├── Kubernetes rollout verification
  └── Optional observability smoke check
```

The optional smoke check should run the Ansible observability validation or a small shell equivalent. It must not expose secrets in console logs.

## 18. Testing and evidence for the rubric

### Metrics evidence

- Generate normal and failed requests.
- Show request rate, error rate, p95 latency, and resource saturation in Grafana.
- Show at least one custom business metric such as employee creation count.

### Logs evidence

- Query `service.name="employee-service"` in Grafana/Loki.
- Search the same event in Kibana/Elasticsearch.
- Demonstrate filtering by level, namespace, pod, and trace ID.
- Confirm credentials and tokens are absent.

### Traces evidence

- Create an employee and open the distributed trace in Jaeger.
- Show API Gateway → employee-service → auth-service → MySQL.
- Show Kafka propagation into audit-service where supported.
- Link a trace to correlated logs.

### Alert evidence

- Stop or scale down a service in a disposable environment.
- Generate 5xx responses or latency.
- Demonstrate Prometheus alert state and Alertmanager delivery.
- Restore the service and show the alert resolves.

### SLO evidence

- Display the SLI query, target, error budget, and burn-rate panel.
- Explain that the local demo window is shorter than a production 30-day window.

## 19. Rollout and rollback criteria

### Rollout gate per service

A service is observability-ready only when:

- The pod is Ready.
- No new application errors are introduced.
- Traces appear in Jaeger.
- Metrics appear in Prometheus.
- Logs appear in Loki and Elasticsearch.
- `trace_id` is present in structured logs.
- Custom SLI metrics are emitted.
- Existing functional and unit tests pass.

### Rollback

- Disable OTEL exporters through environment variables if telemetry causes startup or runtime problems.
- Revert the service image/configuration to the previous tag.
- Keep health probes and core application behavior unchanged.
- Remove the observability namespace only in a disposable environment; never delete application PVCs as part of observability rollback.

## 20. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Elasticsearch consumes too much memory in Kind | Use a Compose profile or separate optional stack; set explicit limits |
| High-cardinality metrics overload Prometheus | Use route templates and bounded labels; review metric cardinality |
| Telemetry export blocks application requests | Use batch processors, bounded queues, timeouts, and fail-open exporters |
| Logs contain credentials | Redaction policy, tests, Gitleaks, and code review |
| Collector becomes a bottleneck | Separate gateway and DaemonSet collectors; resource limits and health probes |
| Trace context lost through Kafka | Propagate W3C `traceparent` in Kafka headers and test the consumer path |
| Duplicate log ingestion | Choose OTEL filelog as the primary Kubernetes path; do not run Promtail/Filebeat simultaneously without a deliberate migration plan |
| Local cluster storage loss | Use PVCs for observability backends where persistence is required; document demo reset behavior |
| Existing probes or config regressions | Instrument one service at a time and run the Ansible health check after each rollout |

## 21. Definition of done

The observability milestone is complete when:

- A documented Docker Compose observability stack starts successfully.
- The Kubernetes observability stack starts in the `observability` namespace.
- At least one Java service and `audit-service` export all three telemetry signals through OTEL.
- Prometheus contains golden-signal and custom business metrics.
- Grafana has provisioned metrics, logs, and traces data sources plus usable dashboards.
- Jaeger displays an end-to-end employee creation trace.
- Loki and Kibana display correlated structured logs.
- At least four alert rules are tested, including service down, error rate, latency, and saturation.
- SLO and error-budget calculations are visible and explained.
- Ansible validates application and observability health without changing workloads.
- Jenkins build/test/deploy behavior remains working.
- No secrets, temporary passwords, tokens, or personal data are emitted into telemetry.
- Tests, lint, health checks, and a demo runbook pass before submission.

## 22. Recommended implementation order for the submission timeline

### Milestone 1 — Core telemetry

- OTEL Collector
- Java agent for one Java service
- Node SDK for `audit-service`
- Jaeger, Prometheus, Loki, Grafana
- One end-to-end trace and basic dashboards

### Milestone 2 — All application services

- Instrument remaining Java services
- Add Kubernetes log collection
- Add structured logging and trace correlation
- Add service and dependency metrics

### Milestone 3 — Kibana and alerting

- Add Elasticsearch/Kibana path
- Add Alertmanager
- Add alert rules and demo webhook receiver
- Add Grafana alert panels

### Milestone 4 — SLOs and operational proof

- Add SLO recording rules and error budgets
- Add failure/load scenarios
- Add Ansible observability checks
- Validate Docker Compose and Kubernetes paths
- Capture screenshots, queries, alert transitions, and test results for evaluation

## Reference labs used

This plan consolidates patterns from:

- `10-observability/lab-01-metrics` — Prometheus/Grafana baseline.
- `10-observability/lab-02a-logging-elk` — Elasticsearch/Kibana logging path.
- `10-observability/lab-02b-logging-loki` — Loki/Grafana logging path.
- `10-observability/lab-03-opentelemetry` — OTLP Collector fan-out to metrics, traces, and logs.
- `10-observability/lab-04-alerting` — Prometheus alert rules, Alertmanager routing, and webhook notifications.
