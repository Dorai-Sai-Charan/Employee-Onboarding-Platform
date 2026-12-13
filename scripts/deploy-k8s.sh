#!/usr/bin/env bash
set -euo pipefail
: "${IMAGE_TAG:?IMAGE_TAG must be set}"
: "${DOCKERHUB_NAMESPACE:?DOCKERHUB_NAMESPACE must be set}"
NAMESPACE="${K8S_NAMESPACE:-eop}"
services=(eureka-server config-server auth-service employee-service workflow-service audit-service api-gateway client)
for service in "${services[@]}"; do
  image="${DOCKERHUB_NAMESPACE}/${service}:${IMAGE_TAG}"
  sed "s#__IMAGE__#${image}#" "${service}/k8s/deployment.yaml" | kubectl apply -n "${NAMESPACE}" -f -
  kubectl apply -n "${NAMESPACE}" -f "${service}/k8s/service.yaml"
done
for service in "${services[@]}"; do kubectl rollout status "deployment/${service}" -n "${NAMESPACE}" --timeout=360s; done
curl --fail --silent --show-error "${SMOKE_URL:-http://localhost:30090/healthz}" >/dev/null
echo "Deployment ${IMAGE_TAG} verified in namespace ${NAMESPACE}."
