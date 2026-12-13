# Employee Onboarding Platform

An onboarding tracker (Dashboard / Employees / Approvals / Access Requests)
backed by 4 microservices — 3 Java Spring Boot services over a shared MySQL
schema (auth, employee, workflow) plus a Node.js audit/notification service
over MongoDB — fronted by a Spring Cloud API Gateway, with Eureka service
discovery and a centralized Config Server. Role-based authorization (HR/Admin,
Manager, IT, New Hire) is enforced end-to-end: the gateway validates the JWT
once and propagates identity downstream — see
[`docs/SERVICE_ARCHITECTURE.md`](docs/SERVICE_ARCHITECTURE.md) and
[`docs/MICROSERVICES_UPGRADE_PLAN.md`](docs/MICROSERVICES_UPGRADE_PLAN.md).

## Run it with Kind
The primary containerized deployment runs in a local Kubernetes cluster created
with [Kind](https://kind.sigs.k8s.io/). Run the commands below from WSL with Docker,
`kind`, and `kubectl` installed. The client is available at
**http://localhost:30090** and the API Gateway at **http://localhost:30080**.

For a new cluster, bootstrap the namespace and shared infrastructure from the
repository root:

```bash
cd platform
MYSQL_USER=root MYSQL_PASSWORD='your-local-mysql-password' \
JWT_SECRET='your-local-jwt-secret' \
GATEWAY_INTERNAL_SECRET='your-local-gateway-secret' ./setup.sh
```

The script creates the `eop-kind` cluster if it does not already exist, then
deploys MySQL, MongoDB, Kafka, runtime secrets, and configuration. It prompts
for Docker Hub credentials used by Kubernetes to pull application images. MySQL
uses the root account in the current manifest; when reusing its existing data
volume, keep the password from its initial setup.

Application images must be pushed to one Docker Hub namespace with a shared tag
before deploying. See [`docs/HOW_TO_RUN.md`](docs/HOW_TO_RUN.md) for the full
build, deploy, verification, and troubleshooting steps. For Jenkins delivery,
see [`docs/CI_CD_SETUP.md`](docs/CI_CD_SETUP.md) and
[`docs/KUBERNETES_DEPLOYMENT.md`](docs/KUBERNETES_DEPLOYMENT.md).

### Optional: Docker Compose
For a local container run without Kubernetes, the repository also supports:

```powershell
docker compose up --build
```

Compose serves the client at **http://localhost:30090** and the gateway at
**http://localhost:9000**. This path is independent of the Kind cluster.

## Delivery automation
The repository contains per-service Jenkinsfiles required by the CI/CD brief and a
root aggregate [`Jenkinsfile`](Jenkinsfile). Images use build-number plus commit tags;
Kubernetes deploys the exact pushed tag into the isolated `eop` namespace. See
[`docs/CI_CD_SETUP.md`](docs/CI_CD_SETUP.md), [`docs/KUBERNETES_DEPLOYMENT.md`](docs/KUBERNETES_DEPLOYMENT.md),
and [`docs/ROLLBACK.md`](docs/ROLLBACK.md).

## Docs
- [`docs/HOW_TO_RUN.md`](docs/HOW_TO_RUN.md) — Kind setup, image deployment, health checks, and common problems
- [`docs/DB_SETUP.md`](docs/DB_SETUP.md) — MySQL/MongoDB connection setup, this machine and new ones
- [`docs/BRD.md`](docs/BRD.md), [`docs/SRS.md`](docs/SRS.md), [`docs/FRD.md`](docs/FRD.md) — business, system, and functional requirements
- [`docs/DB_ARCHITECTURE.md`](docs/DB_ARCHITECTURE.md) — MySQL/MongoDB schema and data flow
- [`docs/TECH_STACK.md`](docs/TECH_STACK.md) — stack choices and rationale
- [`docs/SERVICE_ARCHITECTURE.md`](docs/SERVICE_ARCHITECTURE.md) — which service owns what, how they connect
- [`docs/MICROSERVICES_UPGRADE_PLAN.md`](docs/MICROSERVICES_UPGRADE_PLAN.md) — the microservices upgrade spec + its "Implementation Notes/Deviations" section

## Structure
- [`eureka-server/`](eureka-server) — service registry (:8761).
- [`config-server/`](config-server) — centralized config (:8888), serves `config-repo/*.yml` to every Java service.
- [`api-gateway/`](api-gateway) — Spring Cloud Gateway (:9000). Single entry point: JWT auth, routing, Bucket4j rate limiting, Resilience4j circuit breakers.
- [`auth-service/`](auth-service) — Spring Boot + MySQL (:8081). Owns `users`/`sessions`. Login, JWT issuance, sessions.
- [`employee-service/`](employee-service) — Spring Boot + MySQL (:8082). Owns `employees`.
- [`workflow-service/`](workflow-service) — Spring Boot + MySQL (:8083). Owns `tasks`/`approval_items`/`access_requests`. Tasks, approvals, access requests, dashboard.
- [`audit-service/`](audit-service) — Express 5 + MongoDB (:5001, renamed from `server-node`). Audit log + notifications, consumes Kafka events from the 3 Java services.
- [`client/`](client) — React 19 + Vite. Unchanged by the microservices upgrade — talks to the gateway instead of individual backends.
- [`database/schema.sql`](database/schema.sql) — reference MySQL schema for the whole shared `eop_core` DB (each service still runs with `ddl-auto: update`, so this is documentation, not a required manual step).
- [`platform/`](platform) — Kind cluster configuration and bootstrap manifests for shared infrastructure.
- [`scripts/`](scripts) — Kubernetes deployment and rollback scripts, plus legacy/local development helpers.
