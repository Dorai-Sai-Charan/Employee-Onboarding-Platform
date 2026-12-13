# Rollback

Deployments use Kubernetes rolling history. A failed rollout must be treated as a failed pipeline, not as success.

```bash
kubectl rollout history deployment/api-gateway -n eop
kubectl rollout undo deployment/api-gateway -n eop
kubectl rollout status deployment/api-gateway -n eop --timeout=180s
curl --fail http://localhost:30080/actuator/health
```

For a specific revision:

```bash
./scripts/rollback-k8s.sh api-gateway 2
```

The same helper works for any application Deployment. Capture `kubectl get deployment -o wide`, pod readiness, and smoke-test output as rollback evidence. Database schema changes are not automatically rolled back; the current services use Hibernate update and schema compatibility must be checked before reverting an image.
