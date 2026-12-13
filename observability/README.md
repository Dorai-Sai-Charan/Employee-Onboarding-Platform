# EOP Observability

This stack is implemented for WSL Ubuntu and uses OpenTelemetry as the common telemetry path.

## Docker Compose demo

From the repository root inside WSL:

```bash
docker compose -f observability/docker-compose.observability.yml up -d
```

The existing application Compose stack is connected to the observability network by the `observability` entries in the root `docker-compose.yml`. Start the observability stack first so the shared `eop-observability` network exists, then start the application stack:

```bash
docker compose -f docker-compose.yml up -d
```

UIs:

- Grafana: http://localhost:13001 (admin/admin)
- Prometheus: http://localhost:19090
- Jaeger: http://localhost:16686
- Kibana: http://localhost:5601
- Elasticsearch: http://localhost:9200
- Loki readiness: http://localhost:3100/ready

The OpenTelemetry Collector accepts OTLP on ports `4317` (gRPC) and `4318` (HTTP/protobuf), exposes Prometheus metrics on `8889`, and exports traces to Jaeger plus logs to Loki and Elasticsearch.

## Kubernetes/Kind demo

Ensure Docker and the `eop-kind` cluster are running, then apply the existing platform bootstrap if required. Deploy observability from the repository root:

```bash
bash scripts/deploy-observability-wsl.sh
```

The script creates the `observability` namespace, creates ConfigMaps from the checked-in Collector/Prometheus/Grafana/Loki/Alertmanager configuration, applies the stack, and injects OTEL environment variables into the existing `eop` service Deployments.

Check the stack:

```bash
kubectl get pods -n observability
kubectl get services -n observability
```

Forward the dashboards:

```bash
kubectl -n observability port-forward svc/grafana 13001:3000
kubectl -n observability port-forward svc/prometheus 19090:9090
kubectl -n observability port-forward svc/jaeger 16686:16686
kubectl -n observability port-forward svc/kibana 5601:5601
```

Run read-only validation:

```bash
ansible-playbook -i ansible/inventory.ini ansible/health-check.yml
ansible-playbook -i ansible/inventory.ini ansible/observability-health-check.yml
```

## Telemetry safety

- Do not add passwords, JWTs, tokens, temporary credentials, or email contents to telemetry attributes.
- Keep metric labels bounded; do not use email addresses or employee IDs as labels.
- The Elasticsearch and Loki storage in this local stack is for development/demo use and should receive persistent storage and authentication before production use.
