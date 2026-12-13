# How to Run - Employee Onboarding Platform

This guide covers the containerized Kubernetes deployment. The local cluster
uses **Kind** inside WSL on Windows. The application runs in the `eop`
namespace with MySQL, MongoDB, Kafka, Eureka, Config Server, the API Gateway,
four domain services, and the React client.

The frontend is available at **http://localhost:30090** and the API Gateway at
**http://localhost:30080**. Run these commands from the WSL distribution that
owns the Kind cluster, not from Windows PowerShell.

## Prerequisites

- WSL 2 with Docker available to the WSL user.
- `kind` and `kubectl` installed in that same WSL distribution.
- Repository checked out in WSL or accessible under `/mnt/c/...`.
- Docker Hub credentials to push private application images and let Kubernetes
  pull them.

Confirm the selected cluster before applying resources:

```bash
kubectl config current-context
kubectl get nodes
```

The expected context is `kind-eop-kind`. Do not apply manifests if another
cluster is selected.

## 1. Bootstrap the cluster and shared services

For a new cluster, run the one-time setup from the repository root:

```bash
cd platform
MYSQL_USER=root MYSQL_PASSWORD='your-local-mysql-password' \
JWT_SECRET='your-local-jwt-secret' \
GATEWAY_INTERNAL_SECRET='your-local-gateway-secret' ./setup.sh
```

The script creates the `eop-kind` cluster using `kind-cluster.yaml` if needed,
then applies the `eop` namespace, runtime configuration, MySQL, MongoDB, Kafka,
and runtime secrets. It prompts for Docker Hub credentials to create the
Kubernetes image-pull secret. Do not commit real credentials.

The current MySQL manifest configures only the `root` account, so use
`MYSQL_USER=root`. If the MySQL PVC already exists, keep the password used when
the database was first initialized; changing the Kubernetes Secret does not
change an existing MySQL user's password. Use demo-only values, not production
credentials.

The script waits for MySQL. Wait for MongoDB and Kafka before deploying the
application:

```bash
kubectl get pods -n eop -w
```

Continue when MySQL, MongoDB, and Kafka are all `1/1 Running` and Ready. Press
`Ctrl+C` to exit the watch; this does not stop the pods. If the cluster and
infrastructure already exist, skip setup and check `kubectl get pods -n eop`.

## 2. Build and push application images

The bootstrap does not build application images. All eight app images must be
available under one Docker Hub namespace and use a shared tag. From the
repository root:

```bash
docker login
export DOCKERHUB_NAMESPACE=your-dockerhub-username
export IMAGE_TAG=local-1

for service in eureka-server config-server auth-service employee-service workflow-service audit-service api-gateway client; do
  docker build -t "$DOCKERHUB_NAMESPACE/$service:$IMAGE_TAG" "$service"
  docker push "$DOCKERHUB_NAMESPACE/$service:$IMAGE_TAG"
done
```

Replace `your-dockerhub-username` with the namespace where the images were
pushed. The Kubernetes pull secret created during bootstrap must be able to
read them. Alternatively, use the root Jenkins pipeline to build and push the
services with a shared tag. The per-service Jenkins jobs may use different
build tags, so use a common tag for the aggregate deploy script.

## 3. Deploy the application

From the repository root, use the same namespace and tag as the pushed images:

```bash
export DOCKERHUB_NAMESPACE=your-dockerhub-username
export IMAGE_TAG=local-1
bash scripts/deploy-k8s.sh
```

The script applies Eureka, Config Server, auth, employee, workflow, audit, API
Gateway, and client Deployments and Services. It waits for rollouts and checks
`http://localhost:30090/healthz`. The default Kubernetes namespace is `eop`.

For Jenkins deployment, configure `DEPLOY_TO_K8S=true`, the Docker Hub
namespace, and kubeconfig access to this Kind cluster.

## 4. Open and verify the application

- Frontend: **http://localhost:30090**
- API Gateway: **http://localhost:30080**

Check pod readiness and the exposed health endpoints:

```bash
kubectl get pods,services -n eop
curl -i http://localhost:30090/healthz
curl -i http://localhost:30080/actuator/health
```

The client health endpoint should return HTTP `200` and `ok`; the gateway
actuator endpoint should report a healthy status. To inspect service discovery,
port-forward Eureka:

```bash
kubectl port-forward -n eop service/eureka-server 18761:8761
```

Then open **http://localhost:18761**. Stop the port-forward with `Ctrl+C`.
Verify actual application behavior by using the frontend to log in and exercise
employee, approval, or access-request workflows. `/healthz` only confirms that
the client server responds; use the browser Developer Tools Network tab to
inspect failed API requests.

## Troubleshooting

```bash
kubectl get pods -n eop
kubectl describe pod POD_NAME -n eop
kubectl logs deployment/DEPLOYMENT_NAME -n eop --tail=100
kubectl get events -n eop --sort-by=.lastTimestamp
```

- `ImagePullBackOff`: check that the image and tag exist under the configured
  namespace and that `dockerhub-pull-secret` can pull them.
- `CrashLoopBackOff` or failed readiness: inspect logs and events; check that
  required databases, Kafka, Config Server, and Eureka are ready.
- Database authentication errors: confirm `mysql-secret` matches the
  password used to initialize the existing MySQL data volume.
- Frontend port unavailable: verify the Kind context, client pod readiness,
  and that the cluster uses `platform/kind-cluster.yaml` with port `30090`.
- API calls fail while the frontend loads: inspect gateway and downstream
  service logs and check service readiness and Eureka registration.

## Optional: Docker Compose

For a containerized local run without Kubernetes, start the root Compose stack:

```powershell
docker compose up --build
```

Compose serves the frontend at **http://localhost:30090** and the gateway at
**http://localhost:9000**. The compose file requires the external
`eop-observability` Docker network; if it does not already exist, create it
first:

```bash
docker network create eop-observability
```

Compose and Kind are separate runtimes and do not share containers, network
state, or data. For CI/CD details, see [`CI_CD_SETUP.md`](CI_CD_SETUP.md); for
the cluster overview, see [`KUBERNETES_DEPLOYMENT.md`](KUBERNETES_DEPLOYMENT.md).