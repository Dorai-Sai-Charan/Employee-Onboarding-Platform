# WSL Observability Runbook

This runbook shows how to start, verify, demonstrate, troubleshoot, and stop the implemented observability stack.

The implementation uses:

- OpenTelemetry Collector for telemetry intake and routing
- Prometheus for metrics
- Grafana for metrics, Loki logs, and Jaeger traces
- Jaeger for distributed traces
- Loki for operational logs
- Elasticsearch and Kibana for full-text log search
- Alertmanager for alert routing
- Ansible for read-only health validation

All commands in this document are intended to run inside **WSL Ubuntu-24.04**.

---

## 1. Open WSL and enter the repository

Open Ubuntu/WSL and run:

```bash
cd /mnt/c/Users/madsaich/Documents/Technical_Training/Employee-Onboarding-and-Access-Provisioning-Platform
```

Confirm the working directory:

```bash
pwd
```

Expected suffix:

```text
Employee-Onboarding-and-Access-Provisioning-Platform
```

---

## 2. Check prerequisites

Run:

```bash
docker --version
docker compose version
kubectl version --client
kind version
ansible --version
node --version
npm --version
mvn --version
```

Docker must be running:

```bash
docker info
```

If Docker is not running and your WSL distribution uses systemd:

```bash
sudo systemctl start docker
```

If `sudo` hangs, use PowerShell instead:

```powershell
wsl -u root -- systemctl start docker
```

---

## 3. Check for port conflicts

The observability stack intentionally uses ports that avoid the existing training stack:

| Component | Host port |
|---|---:|
| Grafana | `13001` |
| Prometheus | `19090` |
| Jaeger | `16686` |
| Loki | `3100` |
| Elasticsearch | `9200` |
| Kibana | `5601` |
| Alertmanager | `9093` |
| OTLP gRPC | `4317` |
| OTLP HTTP | `4318` |

Check ports from WSL:

```bash
ss -ltn | grep -E ':(13001|19090|16686|3100|9200|5601|9093|4317|4318)\\b' || true
```

If an unrelated process owns a required port, stop that process or update the host-port mapping in `observability/docker-compose.observability.yml`.

Do not change the internal container ports.

---

## 4. Start the observability Docker Compose stack

Start the stack first. This also creates the shared Docker network named `eop-observability`.

```bash
docker compose \
  -f observability/docker-compose.observability.yml \
  up -d
```

Check container status:

```bash
docker compose \
  -f observability/docker-compose.observability.yml \
  ps
```

Every service should eventually show `Up`.

View all observability logs:

```bash
docker compose \
  -f observability/docker-compose.observability.yml \
  logs -f --tail=100
```

View only the Collector logs:

```bash
docker compose \
  -f observability/docker-compose.observability.yml \
  logs -f otel-collector
```

Stop following logs with `Ctrl+C`. This does not stop containers.

---

## 5. Verify observability endpoints

Run these checks:

```bash
curl -f http://localhost:13001/api/health
curl -f http://localhost:19090/-/ready
curl -f http://localhost:16686
curl -f http://localhost:3100/ready
curl -f http://localhost:9200/_cluster/health
curl -f http://localhost:5601/api/status
```

Expected results:

- Grafana: HTTP `200`
- Prometheus: HTTP `200`
- Jaeger: HTTP `200`
- Loki: response contains `ready`
- Elasticsearch: JSON cluster-health response
- Kibana: JSON status response

If Loki returns `503` immediately after startup, wait 20–60 seconds and retry. Loki and Elasticsearch need initialization time.

---

## 6. Open the observability user interfaces

Open these URLs in the Windows browser:

```text
Grafana:     http://localhost:13001
Prometheus:  http://localhost:19090
Jaeger:      http://localhost:16686
Kibana:      http://localhost:5601
```

Grafana development credentials:

```text
Username: admin
Password: admin
```

Grafana should already have these provisioned data sources:

- Prometheus
- Loki
- Jaeger
- Elasticsearch

Open the Grafana dashboard:

```text
Dashboards → Employee Onboarding Platform → EOP Golden Signals
```

The dashboard contains request traffic, HTTP 5xx rate, p95 latency, and recent error logs.

---

## 7. Start the existing application with Docker Compose

Only run this after the observability stack is running. The application Compose file is connected to the shared `eop-observability` network.

```bash
docker compose up -d --build
```

The first build may take several minutes because:

- Java services download Maven dependencies.
- Java images download the pinned OpenTelemetry Java agent.
- The Node.js service installs OpenTelemetry dependencies.

Check application status:

```bash
docker compose ps
```

Check application logs:

```bash
docker compose logs -f --tail=100
```

Open the application:

```text
http://localhost:30090
```

The application services use this OTLP endpoint internally:

```text
http://otel-collector:4318
```

---

## 8. Generate application telemetry

Use the application normally, or generate basic traffic:

```bash
for i in $(seq 1 20); do
  curl -sS -o /dev/null http://localhost:30090/healthz || true
done
```

For authenticated application flows, use the UI at:

```text
http://localhost:30090
```

Recommended demo flow:

1. Log in as HR/Admin.
2. Create an employee.
3. Complete or update an onboarding task.
4. Approve or reject an approval item.
5. Open the audit log.
6. Inspect the resulting trace, metrics, and logs.

Do not display temporary passwords or sensitive notification message contents during a public demo.

---

## 9. Verify metrics in Prometheus

Open:

```text
http://localhost:19090/graph
```

Run these queries:

### Target health

```promql
up
```

### Request traffic

```promql
sum by (service_name) (rate(http_server_requests_total[5m]))
```

### HTTP error rate

```promql
100 * sum(rate(http_server_requests_total{http_response_status_code=~"5.."}[5m]))
/
sum(rate(http_server_requests_total[5m]))
```

### p95 latency

```promql
histogram_quantile(
  0.95,
  sum by (le, service_name) (
    rate(http_server_request_duration_seconds_bucket[5m])
  )
)
```

### Audit notification metric

```promql
eop_notifications_processed_total
```

### Audit log metric

```promql
eop_audit_logs_created_total
```

If metrics are not visible immediately, generate traffic and wait for the OTEL batch/export interval.

---

## 10. Verify traces in Jaeger

Open:

```text
http://localhost:16686
```

Search by:

```text
Service: auth-service
Service: employee-service
Service: audit-service
```

For an employee creation flow, the expected trace path is approximately:

```text
API Gateway
  → employee-service
  → auth-service
  → MySQL
  → Kafka
  → audit-service
  → MongoDB
```

The Java services use the pinned OpenTelemetry Java agent. The Node.js audit service initializes OpenTelemetry before Express, KafkaJS, Mongoose, and Eureka are loaded.

---

## 11. Verify logs in Grafana/Loki

Open Grafana:

```text
http://localhost:13001
```

Go to:

```text
Explore → Loki
```

Example queries:

```logql
{job=~".*"}
```

Error logs:

```logql
{job=~".*"} |~ "(?i)(error|exception|failed)"
```

Service-filtered logs:

```logql
{service_name="audit-service"}
```

The Collector receives application telemetry through OTLP and can also read Kubernetes container log files when running as a Kubernetes DaemonSet.

---

## 12. Verify logs in Kibana/Elasticsearch

Open:

```text
http://localhost:5601
```

Create a data view:


```text
Index pattern: eop-logs*
Time field: timestamp
```

If the Collector creates a single index named `eop-logs`, use:

```text
Index pattern: eop-logs
```

Search examples:

```text
service.name : "audit-service"
```

```text
level : "ERROR"
```

```text
message : "Kafka"
```

Kibana is intended for full-text log investigation. Grafana/Loki is intended for fast operational log correlation with metrics and traces.

---

## 13. Check alerts

Open Prometheus:

```text
http://localhost:19090/alerts
```

Configured alert categories include:

- Prometheus target down
- HTTP 5xx rate above 5%
- HTTP p95 latency above 500ms
- Collector memory pressure

Open Alertmanager:

```text
http://localhost:9093
```

The default local configuration has no external receiver, so it is safe for local use. Add Slack/email/webhook credentials only through environment-specific configuration; do not commit them.

---

## 14. Kubernetes observability setup

The current WSL state may not have a Kind cluster after cleanup. Check first:

```bash
kind get clusters
kubectl config current-context
```

If no cluster exists, bootstrap the existing platform:

```bash
cd platform
bash setup.sh
cd ..
```

The setup script may request Docker Hub credentials for the Kubernetes pull secret.

Deploy the application through the existing Jenkins/deployment process first. Then deploy observability:

```bash
chmod +x scripts/deploy-observability-wsl.sh
bash scripts/deploy-observability-wsl.sh
```

Check observability pods:

```bash
kubectl get pods -n observability
kubectl get services -n observability
```

Check application pods:

```bash
kubectl get pods -n eop
```

Forward Kubernetes UIs:

```bash
kubectl -n observability port-forward svc/grafana 13001:3000
kubectl -n observability port-forward svc/prometheus 19090:9090
kubectl -n observability port-forward svc/jaeger 16686:16686
kubectl -n observability port-forward svc/kibana 5601:5601
```

Use separate terminals for each port-forward.

The deployment script adds OTEL environment variables to these existing application Deployments:

```text
api-gateway
auth-service
employee-service
workflow-service
eureka-server
config-server
audit-service
```

This triggers application rollouts but does not change their business behavior.

---

## 15. Run Ansible validation

Application health check:

```bash
ansible-playbook \
  -i ansible/inventory.ini \
  ansible/health-check.yml
```

Observability health check:

```bash
ansible-playbook \
  -i ansible/inventory.ini \
  ansible/observability-health-check.yml
```

Expected successful result:

```text
changed=0
failed=0
```

The observability playbook is read-only. It does not deploy, restart, scale, or modify workloads.

---

## 16. Troubleshooting

### OTEL Collector is restarting

```bash
docker logs observability-otel-collector-1
```

Check:

- OTLP exporter endpoints
- Loki configuration
- Elasticsearch availability
- Collector configuration syntax

### Loki returns 503 immediately

Wait for initialization:

```bash
sleep 30
curl http://localhost:3100/ready
```

Then inspect:

```bash
docker logs observability-loki-1
```

### Port is already allocated

Find the owner:

```bash
ss -ltnp | grep ':19090'
```

Or:

```bash
docker ps --format 'table {{.Names}}\\t{{.Ports}}'
```

Change only the host-side port in Compose. Keep the container-side port unchanged.

### Grafana has no data

Check:

```bash
docker logs observability-otel-collector-1
docker logs observability-prometheus-1
```

Then generate application traffic and wait at least 15–30 seconds.

### Java service starts but no traces appear

Check the runtime image contains the agent:

```bash
docker run --rm --entrypoint sh eop-auth-otel:test \
  -c 'ls -lh /otel/opentelemetry-javaagent.jar'
```

Check the container environment:

```bash
docker inspect <container-name> | grep OTEL
```

### Node.js telemetry does not appear

Rebuild the audit image after the dependency change:

```bash
docker compose build audit-service
docker compose up -d audit-service
```

Check:

```bash
docker compose logs -f audit-service
```

You should see:

```text
OpenTelemetry initialized for audit-service
```

---

## 17. Stop and clean up

Stop only the observability stack:

```bash
docker compose \
  -f observability/docker-compose.observability.yml \
  down
```

Stop the application stack without deleting volumes:

```bash
docker compose down
```

Do not use `down -v` unless you intentionally want to delete local Compose database data.

Remove only the Kubernetes observability namespace:

```bash
kubectl delete namespace observability
```

Do not delete the `eop` namespace or application PVCs as part of observability cleanup.

---

## 18. Final verification checklist

Before the demo or evaluation, verify:

- [ ] `docker compose ... config -q` passes.
- [ ] All observability containers are `Up`.
- [ ] Grafana opens at `localhost:13001`.
- [ ] Prometheus opens at `localhost:19090`.
- [ ] Jaeger opens at `localhost:16686`.
- [ ] Loki readiness returns HTTP 200.
- [ ] Elasticsearch returns cluster health.
- [ ] Kibana opens at `localhost:5601`.
- [ ] `up` metrics are visible in Prometheus.
- [ ] Custom audit metrics are visible after application activity.
- [ ] A distributed trace is visible in Jaeger.
- [ ] Logs are visible in Loki and Kibana.
- [ ] Alert rules are visible in Prometheus.
- [ ] Application Ansible health check passes.
- [ ] Observability Ansible health check passes.
- [ ] No passwords, JWTs, tokens, or temporary credentials appear in telemetry.

---

## 19. Jenkins and corporate Bitbucket workflow

Jenkins is installed natively in WSL and checks out repositories into:

```text
/var/lib/jenkins/workspace/<job-name>
```

It is not using a `/workspace` Docker mount in this project.

For corporate Bitbucket, configure each Jenkins job under **Configure → Pipeline → Pipeline script from SCM**:

```text
SCM: Git
Repository URL: https://tools.publicis.sapient.com/bitbucket/scm/psjseb/dorai-sai-charan.git
Branch: */main
Credentials: corporate Bitbucket HTTP token credential
```

Use a Jenkins credential of type **Username with password**:

```text
Username: corporate Bitbucket username
Password: corporate Bitbucket HTTP access token
```

Do not use GitHub or Docker Hub credentials for Bitbucket. Do not put the token in the repository URL.

The Script Path remains service-specific:

```text
Root job: Jenkinsfile
auth-service job: auth-service/Jenkinsfile
employee-service job: employee-service/Jenkinsfile
audit-service job: audit-service/Jenkinsfile
```

You do not need to edit `checkout scm` in the Jenkinsfiles. The repository URL is stored in the Jenkins job configuration. Update every job only if you use separate Jenkins jobs; update only the root job if you use the root pipeline.

After changing the repository configuration, run the first build manually with **Build Now**. Subsequent changes require:

```bash
git add <intended-files>
git commit -m "message"
git push <configured-remote> main
```

Jenkins then detects the commit through `pollSCM('H/5 * * * *')`.

### Corporate-network-safe Java agent build

The Java Dockerfiles download the pinned OpenTelemetry Java agent through Maven Central during the builder stage. They do not download it from GitHub Releases, which can time out behind the corporate network.

If Jenkins fails at the agent-download step, inspect:

```bash
journalctl -u jenkins.service -n 100 --no-pager
```

and verify Maven Central access from WSL:

```bash
curl -I https://repo.maven.apache.org/maven2/io/opentelemetry/javaagent/opentelemetry-javaagent/2.5.0/opentelemetry-javaagent-2.5.0.jar
```

---

## 20. Kubernetes-only application and observability path

The primary project runtime is Kubernetes. The root application Compose file is optional and is not required for the demo.

Do not use this for the Kubernetes demo:

```bash
docker compose up -d --build
```

If it reports an obsolete `bitnami/kafka:3.7` manifest, use the Kubernetes path instead.

Select the application cluster:

```bash
kubectl config use-context kind-eop-kind
```

Start or verify Jenkins, then run the root Jenkins pipeline with:

```text
DOCKERHUB_NAMESPACE=doraisaicharan
DEPLOY_TO_K8S=true
```

The pipeline builds new immutable images containing the OTEL Java agent and Node.js telemetry changes, pushes them to Docker Hub, applies the Kubernetes Deployments, and verifies rollouts.

After application Deployments exist, apply OTEL settings and the observability stack:

```bash
bash scripts/deploy-observability-wsl.sh
```

Verify:

```bash
kubectl get pods -n eop
kubectl get pods -n observability
ansible-playbook -i ansible/inventory.ini ansible/health-check.yml
ansible-playbook -i ansible/inventory.ini ansible/observability-health-check.yml
```

Expected Ansible result:

```text
changed=0
failed=0
```
