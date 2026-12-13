#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OBS_NAMESPACE="observability"

kubectl apply -f "$ROOT_DIR/platform/observability/namespace.yaml"

apply_configmap() {
  local name="$1"
  shift
  kubectl create configmap "$name" -n "$OBS_NAMESPACE" "$@" \
    --dry-run=client -o yaml | kubectl apply -f -
}

apply_configmap otel-collector-config \
  --from-file=otel-collector-config.yml="$ROOT_DIR/observability/otel-collector/otel-collector-config.yml"
apply_configmap prometheus-config \
  --from-file=prometheus.yml="$ROOT_DIR/observability/prometheus/prometheus.yml"
apply_configmap prometheus-alerts \
  --from-file=alerts.yml="$ROOT_DIR/observability/prometheus/alerts.yml"
apply_configmap loki-config \
  --from-file=loki-config.yml="$ROOT_DIR/observability/loki/loki-config.yml"
apply_configmap alertmanager-config \
  --from-file=alertmanager.yml="$ROOT_DIR/observability/alertmanager/alertmanager.yml"
apply_configmap grafana-datasources \
  --from-file=datasources.yml="$ROOT_DIR/observability/grafana/provisioning/datasources/datasources.yml"
apply_configmap grafana-dashboard-provider \
  --from-file=dashboard-provider.yml="$ROOT_DIR/observability/grafana/provisioning/dashboards/dashboard-provider.yml"
apply_configmap grafana-dashboards \
  --from-file=eop-overview.json="$ROOT_DIR/observability/grafana/dashboards/eop-overview.json" \
  --from-file=eop-live-logs.json="$ROOT_DIR/observability/grafana/dashboards/eop-live-logs.json"

kubectl apply -f "$ROOT_DIR/platform/observability/stack.yaml"

# ConfigMap changes are not automatically reloaded by a DaemonSet. Restart the
# Collector so routing and label changes take effect on every node.
kubectl -n "$OBS_NAMESPACE" rollout restart daemonset/otel-collector

# Add OTEL configuration to existing application Deployments. This is
# intentionally separate from application manifests so the current rollout
# contract remains unchanged. Re-running is idempotent.
for service in api-gateway auth-service employee-service workflow-service eureka-server config-server audit-service; do
  if kubectl -n eop get deployment "$service" >/dev/null 2>&1; then
    kubectl -n eop set env "deployment/$service" \
      OTEL_SERVICE_NAME="$service" \
      OTEL_EXPORTER_OTLP_ENDPOINT="http://otel-collector.observability.svc.cluster.local:4318" \
      OTEL_EXPORTER_OTLP_PROTOCOL="http/protobuf" \
      OTEL_TRACES_EXPORTER="otlp" \
      OTEL_METRICS_EXPORTER="otlp" \
      OTEL_LOGS_EXPORTER="none" \
      OTEL_PROPAGATORS="tracecontext,baggage" \
      OTEL_RESOURCE_ATTRIBUTES="deployment.environment=local"
  else
    echo "Skipping OTEL environment for absent deployment/$service"
  fi
done

kubectl -n observability rollout status daemonset/otel-collector --timeout=180s
for service in prometheus grafana jaeger loki elasticsearch kibana alertmanager; do
  kubectl -n observability rollout status "deployment/$service" --timeout=180s || true
done

echo "Observability stack applied in namespace $OBS_NAMESPACE."
echo "Grafana:     kubectl -n observability port-forward svc/grafana 13001:3000"
echo "Prometheus:  kubectl -n observability port-forward svc/prometheus 19090:9090"
echo "Jaeger:      kubectl -n observability port-forward svc/jaeger 16686:16686"
echo "Kibana:      kubectl -n observability port-forward svc/kibana 5601:5601"
