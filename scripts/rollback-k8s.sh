#!/usr/bin/env bash
set -euo pipefail
NAMESPACE="${K8S_NAMESPACE:-eop}"
SERVICE="${1:?Usage: rollback-k8s.sh <deployment-name> [revision]}"
REVISION="${2:-}"
if [[ -n "$REVISION" ]]; then kubectl rollout undo "deployment/$SERVICE" -n "$NAMESPACE" --to-revision="$REVISION"; else kubectl rollout undo "deployment/$SERVICE" -n "$NAMESPACE"; fi
kubectl rollout status "deployment/$SERVICE" -n "$NAMESPACE" --timeout=180s
kubectl get deployment "$SERVICE" -n "$NAMESPACE" -o wide
