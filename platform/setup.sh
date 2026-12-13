#!/usr/bin/env bash
# One-time cluster bootstrap. Run once from WSL before any Jenkins pipeline
# executes its Deploy stage. Re-running is safe (kubectl apply is
# idempotent; kind create cluster is skipped if the cluster already exists).
set -euo pipefail

CLUSTER_NAME="eop-kind"

if ! kind get clusters | grep -qx "${CLUSTER_NAME}"; then
  kind create cluster --name "${CLUSTER_NAME}" --config kind-cluster.yaml
else
  echo "kind cluster '${CLUSTER_NAME}' already exists, skipping create"
fi

kubectl apply -f namespace.yaml
kubectl apply -f configmap.yaml
kubectl apply -f mysql.yaml
kubectl apply -f mongo.yaml
kubectl apply -f kafka.yaml

# Runtime secrets are created imperatively so credentials never sit in Git.
kubectl -n eop create secret generic mysql-secret \
  --from-literal=username="${MYSQL_USER:-root}" \
  --from-literal=password="${MYSQL_PASSWORD:-root}" \
  --dry-run=client -o yaml | kubectl apply -f -
kubectl -n eop create secret generic eop-shared-secrets \
  --from-literal=jwt-secret="${JWT_SECRET:-dev-only-shared-secret-change-me-32chars-min}" \
  --from-literal=gateway-internal-secret="${GATEWAY_INTERNAL_SECRET:-dev-only-internal-secret-change-me}" \
  --dry-run=client -o yaml | kubectl apply -f -

# Docker Hub pull secret - created imperatively so credentials never sit in
# a committed YAML file. Prompts once; re-run to rotate credentials.
if ! kubectl get secret dockerhub-pull-secret -n eop >/dev/null 2>&1; then
  read -rp "Docker Hub username: " DH_USER
  read -rsp "Docker Hub password/access token: " DH_PASS
  echo
  kubectl create secret docker-registry dockerhub-pull-secret \
    -n eop \
    --docker-username="${DH_USER}" \
    --docker-password="${DH_PASS}"
else
  echo "dockerhub-pull-secret already exists, skipping"
fi

echo "Waiting for mysql to be ready..."
kubectl rollout status statefulset/mysql -n eop --timeout=180s

echo "Bootstrap complete. Cluster '${CLUSTER_NAME}' is ready for service deploys."
