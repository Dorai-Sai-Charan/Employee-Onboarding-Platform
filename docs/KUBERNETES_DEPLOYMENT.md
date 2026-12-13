# Kubernetes deployment

## Bootstrap

From WSL, with Docker, kind and kubectl available:

```bash
cd platform
chmod +x setup.sh
MYSQL_USER=eop_app MYSQL_PASSWORD='change-me' JWT_SECRET='random-32-character-value' GATEWAY_INTERNAL_SECRET='random-internal-value' ./setup.sh
kubectl apply -f rbac.yaml
```

`setup.sh` creates the `eop` namespace, ConfigMap, MySQL, MongoDB, Kafka and runtime Secrets. Docker Hub pull credentials are requested interactively and are never stored in YAML.

## Workloads

The namespace contains Eureka, Config Server, auth, employee, workflow, audit, API Gateway, and client Deployments. Internal services are ClusterIP. The API Gateway is NodePort `30080`; the client is NodePort `30090`. All application Deployments use rolling updates, resource requests/limits, readiness/liveness probes, and `dockerhub-pull-secret`.

```bash
kubectl get pods,svc -n eop
kubectl rollout status deployment/api-gateway -n eop
curl http://localhost:30090/healthz
curl http://localhost:30080/actuator/health
```

An Ingress is intentionally not required for the kind demo; NodePort is the documented external access path. The client proxies `/api` and `/audit-api` to the internal `api-gateway` Service.

## Troubleshooting

Use `kubectl describe pod <pod> -n eop`, `kubectl logs deployment/<service> -n eop`, and `kubectl get events -n eop --sort-by=.lastTimestamp`. Check image-pull credentials, Mongo/Kafka readiness, and Config Server/Eureka readiness before debugging business services.
