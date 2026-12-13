# EOP CI/CD Implementation Brief: Jenkins + Docker + kind + Docker Hub

This is a self-contained implementation brief. Hand this document to an engineer or an AI
coding agent and it should be enough context to implement (or resume implementing) the
full CI/CD pipeline for the Employee Onboarding Platform (EOP) without re-deriving any of
the decisions below.

## 1. Goal

For each microservice in this repo (and the React client), stand up:

1. A per-service Jenkins Pipeline job that polls this GitHub repo, scans for committed
   secrets, builds and tests the service, builds a Docker image, pushes it to Docker Hub,
   and deploys it into a local Kubernetes cluster.
2. A one-time local Kubernetes cluster (via `kind`) running the databases, Kafka, and
   every microservice, wired together so it behaves like the current manually-run local
   dev environment (see `docs/HOW_TO_RUN.md`) but fully containerized and orchestrated.
3. Docker Hub as the single image registry.

This is a training/demo project, not production infrastructure. Prioritize low
complexity over robustness: single environment (no staging/prod split), single Docker
Hub account, single kind cluster, `pollSCM`-based triggering (no webhooks - Jenkins is
not publicly reachable from a local machine).

## 2. Step-by-step implementation process

Follow these in order. Each step links to the section below with the full detail and
copy-paste templates.

1. **Set up tooling in WSL** - install Docker Engine, `kubectl`, `kind`, JDK 17 + Maven
   (for building the services), JDK 21 (Jenkins's own runtime), `gitleaks`, and Jenkins,
   all natively inside WSL. See §3.
2. **Create a Docker Hub account and access token** (Account Settings → Security → New
   Access Token, Read & Write scope). See §8.
3. **Configure Jenkins headlessly** - skip the setup wizard, create the admin account,
   set the Jenkins root URL, install the required plugins, grant the `jenkins` user
   Docker + kubeconfig access, and add the `dockerhub-credentials` credential. See §7.
4. **Bootstrap the kind cluster once** by running `platform/setup.sh` - creates the
   cluster, the `eop` namespace, the shared secrets, the MySQL/MongoDB/Kafka workloads,
   and the Docker Hub image-pull secret. See §6.
5. **For each microservice**, add `Dockerfile`, `Jenkinsfile` (including the Secret Scan
   stage), and `k8s/deployment.yaml` + `k8s/service.yaml`, following the exact templates
   in §5. Confirm the service's `application.yml`/config already reads its dependency
   URLs from env vars before assuming the k8s manifest pattern transfers unchanged.
6. **Commit and push** each service's new files to the `Microservices` branch of the
   shared repo.
7. **Create one Jenkins Pipeline job per service** - "Pipeline script from SCM", the same
   repo URL and branch for every job, only the Script Path differs
   (`<service>/Jenkinsfile`).
8. **Trigger each job's first build manually** - `pollSCM` only starts firing after a
   job's first registered build.
9. **Verify** each pipeline actually did its job: no secrets flagged, new image tag on
   Docker Hub, pod `Running`/`Ready` in `kubectl get pods -n eop`, service reachable
   in-cluster (and via NodePort for `api-gateway`/`client`). See §10 for full acceptance
   criteria.
10. **Repeat steps 5-9** for every remaining service until the checklist in §9 is clear.

## 3. Environment

Everything runs **inside WSL** on Windows - not Docker Desktop, not a separate VM.
Native installs of Docker Engine, `kubectl`, `kind`, `gitleaks`, JDK, Maven, and Jenkins
all live in the same WSL distro so there's one environment to reason about.

Required tools (native apt/binary installs inside WSL, not Windows-side):
- Docker Engine (`docker.io` apt package - do NOT rely on Docker Desktop's WSL
  integration; the whole point is a self-contained WSL setup)
- `kubectl` (latest stable, from `dl.k8s.io`)
- `kind` (latest, from `kind.sigs.k8s.io`)
- OpenJDK 17 + Maven (for building the Java services - `openjdk-17-jdk maven` via apt)
- **OpenJDK 21** separately for Jenkins itself - Jenkins 2.5xx requires Java 21+ to run,
  even though the application services target Java 17. Two JDKs coexist; Jenkins must
  launch on 21 (`update-alternatives --set java .../java-21-openjdk-amd64/bin/java`,
  or point `JAVA_HOME`/`JENKINS_JAVA_CMD` at it explicitly) while `mvn` inside pipelines
  still produces Java-17-target bytecode fine.
- `gitleaks` (secret-scanning CLI, used in every Jenkinsfile's Secret Scan stage -
  install the latest release binary):
  ```bash
  curl -fsSL -o /tmp/gitleaks.tar.gz \
    "$(curl -fsSL https://api.github.com/repos/gitleaks/gitleaks/releases/latest \
       | grep -o 'https://[^"]*linux_x64\.tar\.gz')"
  tar -xzf /tmp/gitleaks.tar.gz -C /usr/local/bin gitleaks
  chmod +x /usr/local/bin/gitleaks
  ```
- Jenkins (native apt install from `pkg.jenkins.io/debian-stable`, **not** Docker)

`localhost:<port>` (not the WSL instance's own IP) is the address to use for reaching
Jenkins or any NodePort service from Windows - WSL forwards ports bound to `127.0.0.1`
inside the distro to Windows' own `localhost`, and that mapping is stable across
restarts, unlike the WSL instance's own IP which can change.

## 4. Repository & branching

- Single monorepo: `https://github.com/Dorai-Sai-Charan/Employee-Onboarding-and-Access-Provisioning-Platform.git`
  (public repo - no Git credential needed for Jenkins to clone it).
- Working branch: `Microservices`.
- **Each microservice gets its own Jenkins Pipeline job, but they all point at the same
  repo/branch** - only the job's "Script Path" differs (e.g. `auth-service/Jenkinsfile`,
  `employee-service/Jenkinsfile`, ...). `pollSCM` per job against a shared repo works
  fine for a project this size; no need to split into per-service repos.

## 5. Per-service layout (the pattern to replicate for every service)

`auth-service` is the reference implementation - fully built and pipeline-verified for
Checkout/Secret-Scan/Build/Test/Docker-Build. Replicate this exact structure for every
other service (`employee-service`, `workflow-service`, `eureka-server`, `config-server`,
`api-gateway`, `audit-service`, `client`), adjusting only the port, image name, env vars,
and (for audit-service/client) the build tool.

```
<service>/
  Dockerfile
  Jenkinsfile
  k8s/
    deployment.yaml
    service.yaml
  src/...            (already exists)
```

### 5.1 Dockerfile pattern

**Java services** (multi-stage, matches `auth-service/Dockerfile`):
```dockerfile
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:17-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=builder /build/target/*.jar app.jar
USER app
EXPOSE <service-port>
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s \
  CMD wget -qO- http://localhost:<service-port>/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
```

**audit-service (Node/Express)** - single-stage:
```dockerfile
FROM node:18-alpine
WORKDIR /app
COPY package*.json ./
RUN npm install --omit=dev
COPY . .
EXPOSE 5001
ENTRYPOINT ["node", "server.js"]
```

**client (React/Vite)** - build then serve statically:
```dockerfile
FROM node:18-alpine AS builder
WORKDIR /app
COPY package*.json ./
RUN npm install
COPY . .
RUN npm run build

FROM nginx:alpine
COPY --from=builder /app/dist /usr/share/nginx/html
EXPOSE 80
```
(client's nginx config needs a reverse-proxy rule for `/api` and `/audit-api` to the
`api-gateway` service - not yet implemented; check `client/.env.development` for the
current `VITE_API_BASE_URL`/`VITE_AUDIT_API_BASE_URL` values to replicate as an nginx
`location` block, or bake them in as build-time env vars instead.)

### 5.2 Jenkinsfile pattern

Copy `auth-service/Jenkinsfile` verbatim and change `IMAGE_NAME`, the `dir('auth-service')`
folder name, and (for non-Maven services) the build/test command. Reference content:

```groovy
// Assumes Jenkins itself runs inside the same WSL distro as Docker and the
// kind cluster, so it inherits the ambient ~/.kube/config that
// `kind create cluster` already wrote - no kubeconfig plumbing needed.
//
// This Jenkinsfile lives in a monorepo alongside the other EOP services.
// "Pipeline script from SCM" checks out the WHOLE repo, so every build/
// docker/deploy step below runs inside dir('<service>') - same pattern
// as the todos-service reference pipeline.
pipeline {

    agent any

    environment {
        IMAGE_NAME    = '<service-name>'
        DOCKERHUB_USER = 'doraisaicharan'
        IMAGE_TAG     = "${env.BUILD_NUMBER}"
        NAMESPACE     = 'eop'
    }

    options {
        buildDiscarder(logRotator(numToKeepStr: '10'))
        timestamps()
        timeout(time: 30, unit: 'MINUTES')
        disableConcurrentBuilds()
    }

    triggers {
        pollSCM('H/5 * * * *')
    }

    stages {

        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Secret Scan') {
            steps {
                sh "gitleaks detect --source ${IMAGE_NAME} --no-git -v --exit-code 1"
            }
        }

        stage('Build & Test') {
            steps {
                dir('<service-name>') {
                    sh 'mvn -B clean test'   // or `npm ci && npm test` for Node/client
                }
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: '<service-name>/target/surefire-reports/*.xml'
                }
            }
        }

        stage('Docker Build') {
            steps {
                dir('<service-name>') {
                    sh "docker build -t ${DOCKERHUB_USER}/${IMAGE_NAME}:${IMAGE_TAG} -t ${DOCKERHUB_USER}/${IMAGE_NAME}:latest ."
                }
            }
        }

        stage('Push to Docker Hub') {
            steps {
                withCredentials([usernamePassword(credentialsId: 'dockerhub-credentials', usernameVariable: 'DOCKER_USER', passwordVariable: 'DOCKER_PASS')]) {
                    sh """
                        echo \${DOCKER_PASS} | docker login -u \${DOCKER_USER} --password-stdin
                        docker push ${DOCKERHUB_USER}/${IMAGE_NAME}:${IMAGE_TAG}
                        docker push ${DOCKERHUB_USER}/${IMAGE_NAME}:latest
                    """
                }
            }
        }

        stage('Deploy to kind') {
            steps {
                dir('<service-name>') {
                    sh """
                        sed "s#__IMAGE__#${DOCKERHUB_USER}/${IMAGE_NAME}:${IMAGE_TAG}#" k8s/deployment.yaml | kubectl apply -n ${NAMESPACE} -f -
                        kubectl apply -n ${NAMESPACE} -f k8s/service.yaml
                        kubectl rollout status deployment/<service-name> -n ${NAMESPACE} --timeout=120s
                    """
                }
            }
        }
    }

    post {
        always {
            sh "docker rmi ${DOCKERHUB_USER}/${IMAGE_NAME}:${IMAGE_TAG} || true"
            cleanWs()
        }
    }
}
```

Key conventions baked into this template - keep them consistent across every service:
- **Secret Scan runs first**, right after checkout and before any build work, so a
  detected secret fails the pipeline fast without wasting build time. It's scoped to
  just that service's folder (`--source ${IMAGE_NAME}`) rather than the whole monorepo
  checkout, since each service's own job only needs to police its own directory.
  `--no-git` scans the working-tree files as of the checked-out commit rather than the
  full git history (faster, and sufficient since this pipeline runs on every push
  anyway). If a scan ever needs to tolerate a known false positive, add a
  `.gitleaks.toml` allowlist at the repo root rather than disabling the stage.
- Image tag = Jenkins `BUILD_NUMBER` (plus a floating `latest`) - simple, monotonic,
  no need for git-sha plumbing.
- `k8s/deployment.yaml` uses the literal placeholder `__IMAGE__`, substituted by `sed` in
  the Deploy stage - this is what makes `kubectl apply` handle both first-deploy and
  redeploy uniformly, no `kubectl set image` vs `create` branching needed.
- No staging/prod split, no manual approval gate (unlike the `todos-service` reference
  pipeline this project was modeled on) - single `eop` namespace is the only environment.

### 5.3 k8s/deployment.yaml + service.yaml pattern

Reference (`auth-service/k8s/deployment.yaml`) - **no application code changes were
needed** to make this work, because every service's `application.yml` already reads its
dependency URLs from env vars with local-dev defaults (`EUREKA_URL`, `CONFIG_SERVER_URL`,
`KAFKA_BOOTSTRAP`, etc.) - confirm this holds for each service before assuming the pattern
transfers directly; check `src/main/resources/application.yml` for the actual property
names and defaults first.

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: <service-name>
  labels:
    app: <service-name>
spec:
  replicas: 1
  selector:
    matchLabels:
      app: <service-name>
  template:
    metadata:
      labels:
        app: <service-name>
    spec:
      imagePullSecrets:
        - name: dockerhub-pull-secret
      containers:
        - name: <service-name>
          image: __IMAGE__   # substituted by the Jenkinsfile's Deploy stage
          ports:
            - containerPort: <port>
          env:
            - name: EUREKA_URL
              value: "http://eureka-server:8761/eureka/"
            - name: CONFIG_SERVER_URL
              value: "http://config-server:8888"
            - name: KAFKA_BOOTSTRAP
              value: "kafka:9092"
            # For MySQL-backed services (auth/employee/workflow), override the whole
            # datasource URL via Spring Boot's standard relaxed env-var binding rather
            # than relying on a MYSQL_PORT-only override (application.yml hardcodes
            # `localhost` as the datasource host, which is wrong inside a pod):
            - name: SPRING_DATASOURCE_URL
              value: "jdbc:mysql://mysql:3306/eop_core?createDatabaseIfNotExist=false&useSSL=false&allowPublicKeyRetrieval=true"
            - name: SPRING_DATASOURCE_USERNAME
              valueFrom:
                secretKeyRef: { name: mysql-secret, key: username }
            - name: SPRING_DATASOURCE_PASSWORD
              valueFrom:
                secretKeyRef: { name: mysql-secret, key: password }
            # For audit-service (MongoDB), point MONGO_URI (or whatever env var its
            # application code actually reads - verify in audit-service source) at
            # mongodb://mongo:27017/eop_audit instead.
            - name: JWT_SECRET
              valueFrom:
                secretKeyRef: { name: eop-shared-secrets, key: jwt-secret }
            - name: GATEWAY_INTERNAL_SECRET
              valueFrom:
                secretKeyRef: { name: eop-shared-secrets, key: gateway-internal-secret }
          resources:
            requests: { cpu: 200m, memory: 384Mi }
            limits: { cpu: 500m, memory: 512Mi }
          livenessProbe:
            httpGet: { path: /actuator/health, port: <port> }
            initialDelaySeconds: 40
            periodSeconds: 10
          readinessProbe:
            httpGet: { path: /actuator/health, port: <port> }
            initialDelaySeconds: 20
            periodSeconds: 5
```

```yaml
apiVersion: v1
kind: Service
metadata:
  name: <service-name>
spec:
  selector:
    app: <service-name>
  ports:
    - protocol: TCP
      port: <port>
      targetPort: <port>
  type: ClusterIP   # NodePort only for api-gateway and client - see 6.1
```

Service DNS naming convention (already relied upon by the running manifests): bare
`<service-name>` resolves in-cluster (`mysql`, `eureka-server`, `config-server`, `kafka`,
`auth-service`, ...). Keep every new service's k8s Service name identical to its
Deployment/app label for this to keep working.

## 6. Platform bootstrap (one-time, NOT run through Jenkins)

Lives in `platform/` at repo root. This is bootstrapped once by hand (a short shell
script), not on every pipeline run - matches "create the cluster once, DBs as pods
created once" from the project brief.

### 6.1 `platform/kind-cluster.yaml`
Single-node kind cluster (control-plane only, no workers - lower complexity than a
multi-node setup for a demo). NodePorts 30080 (api-gateway) and 30090 (client) mapped to
the WSL host so they're reachable at `localhost:<port>` from Windows too:
```yaml
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
  - role: control-plane
    extraPortMappings:
      - containerPort: 30080
        hostPort: 30080
      - containerPort: 30090
        hostPort: 30090
```
(Only `auth-service`'s Service is ClusterIP-only so far since it's not meant for direct
external access. `api-gateway`'s Service should be `NodePort` with `nodePort: 30080`, and
`client`'s with `nodePort: 30090`, once those are built - matching the mappings above.)

### 6.2 `platform/namespace.yaml`
```yaml
apiVersion: v1
kind: Namespace
metadata:
  name: eop
```

### 6.3 `platform/secrets.yaml`
Dev-only placeholder values matching each service's existing local-dev defaults (same
`root`/`root` MySQL and `dev-only-*-change-me` strings already in `application.yml`) -
fine for a training demo, never reuse elsewhere:
```yaml
apiVersion: v1
kind: Secret
metadata:
  name: mysql-secret
  namespace: eop
type: Opaque
data:
  username: cm9vdA==      # root
  password: cm9vdA==      # root

---

apiVersion: v1
kind: Secret
metadata:
  name: eop-shared-secrets
  namespace: eop
type: Opaque
data:
  jwt-secret: ZGV2LW9ubHktc2hhcmVkLXNlY3JldC1jaGFuZ2UtbWUtMzJjaGFycy1taW4=
  gateway-internal-secret: ZGV2LW9ubHktaW50ZXJuYWwtc2VjcmV0LWNoYW5nZS1tZQ==
```
A MongoDB equivalent (`mongo-secret`) still needs to be added for `audit-service`, plus a
`mongo.yaml` StatefulSet following the exact pattern in 6.4 below (swap `mysql:8.0` for a
`mongo:<tag>` image, port 27017, no `MYSQL_DATABASE`-style env needed since Mongo creates
DBs lazily). Kafka also still needs a manifest - a single-container KRaft-mode Kafka
Deployment (no Zookeeper) keeps this simple; use a maintained image such as
`bitnami/kafka` or `apache/kafka` with KRaft env vars set.

### 6.4 `platform/mysql.yaml`
```yaml
# kind ships a default "standard" StorageClass (local-path-provisioner), so
# the PVC below is dynamically provisioned - no manual PersistentVolume
# needed, unlike the static hostPath PV pattern from the training material.
apiVersion: v1
kind: Service
metadata:
  name: mysql
  namespace: eop
spec:
  selector:
    app: mysql
  ports:
    - protocol: TCP
      port: 3306
      targetPort: 3306
  clusterIP: None

---

apiVersion: apps/v1
kind: StatefulSet
metadata:
  name: mysql
  namespace: eop
spec:
  serviceName: "mysql"
  replicas: 1
  selector:
    matchLabels: { app: mysql }
  template:
    metadata:
      labels: { app: mysql }
    spec:
      containers:
        - name: mysql
          image: mysql:8.0
          ports: [{ containerPort: 3306 }]
          env:
            - name: MYSQL_DATABASE
              value: eop_core
            - name: MYSQL_ROOT_PASSWORD
              valueFrom:
                secretKeyRef: { name: mysql-secret, key: password }
          livenessProbe:
            exec: { command: ["mysqladmin", "ping", "-h", "localhost"] }
            initialDelaySeconds: 30
            periodSeconds: 10
          readinessProbe:
            exec: { command: ["mysqladmin", "ping", "-h", "localhost"] }
            initialDelaySeconds: 10
            periodSeconds: 5
          volumeMounts:
            - { name: mysql-storage, mountPath: /var/lib/mysql }
  volumeClaimTemplates:
    - metadata: { name: mysql-storage }
      spec:
        accessModes: ["ReadWriteOnce"]
        resources: { requests: { storage: 1Gi } }
```
Note: only **one** MySQL StatefulSet for all three Java services (`auth-service`,
`employee-service`, `workflow-service`) - they share the `eop_core` schema today, so don't
create per-service MySQL instances.

### 6.5 `platform/setup.sh`
Idempotent bootstrap entrypoint - creates the cluster if it doesn't exist, applies
namespace/secrets/mysql (and once written, mongo/kafka too), and prompts once for Docker
Hub credentials to create the image-pull secret (kept out of committed YAML):
```bash
#!/usr/bin/env bash
set -euo pipefail

CLUSTER_NAME="eop-kind"

if ! kind get clusters | grep -qx "${CLUSTER_NAME}"; then
  kind create cluster --name "${CLUSTER_NAME}" --config kind-cluster.yaml
else
  echo "kind cluster '${CLUSTER_NAME}' already exists, skipping create"
fi

kubectl apply -f namespace.yaml
kubectl apply -f secrets.yaml
kubectl apply -f mysql.yaml
# TODO once written: kubectl apply -f mongo.yaml && kubectl apply -f kafka.yaml

if ! kubectl get secret dockerhub-pull-secret -n eop >/dev/null 2>&1; then
  read -rp "Docker Hub username: " DH_USER
  read -rsp "Docker Hub password/access token: " DH_PASS
  echo
  kubectl create secret docker-registry dockerhub-pull-secret \
    -n eop --docker-username="${DH_USER}" --docker-password="${DH_PASS}"
else
  echo "dockerhub-pull-secret already exists, skipping"
fi

kubectl rollout status statefulset/mysql -n eop --timeout=180s
echo "Bootstrap complete."
```

## 7. Jenkins setup checklist

1. Install natively via apt (see §3 for the JDK-21 requirement and the current signing
   key from `pkg.jenkins.io/debian-stable`).
2. Skip the setup wizard headlessly: add `-Djenkins.install.runSetupWizard=false` to
   `JAVA_ARGS` in `/etc/default/jenkins`.
3. Create the admin account and security realm via an **idempotent**
   `/var/lib/jenkins/init.groovy.d/` script - name it so it sorts and runs deterministically
   (e.g. `005-basic-security.groovy`), and make it check-before-create so re-running on
   every boot doesn't reset a password you changed later through a *different*
   init.groovy.d script. Number every init.groovy.d script and keep the ordering
   intentional.
4. Configure `jenkins.model.JenkinsLocationConfiguration` (the Jenkins root URL,
   `http://localhost:8080/`) via the same init.groovy.d mechanism - without this, the
   Jenkins CLI fails every command with `Jenkins URL is not configured`.
5. Install plugins via an init.groovy.d script driving `Jenkins.get().getUpdateCenter()`
   (no GUI, no `install-plugins.sh` - that's Docker-image-specific tooling not present on
   a bare apt install): `git`, `workflow-aggregator` (brings the whole Pipeline plugin
   family), `credentials-binding`, `timestamper`, `ws-cleanup`.
6. `usermod -aG docker jenkins` + copy the kind cluster's kubeconfig into
   `/var/lib/jenkins/.kube/config` (`chown -R jenkins:jenkins`) so pipeline `sh` steps can
   run `docker build`/`push` and `kubectl apply` directly, matching the assumption baked
   into every Jenkinsfile ("Jenkins itself runs inside the same WSL distro... inherits
   the ambient kubeconfig").
7. Add the `dockerhub-credentials` Jenkins credential (Username with password: Docker Hub
   username + an access token, **not** the account password) - either through the UI, or
   the same init.groovy.d credentials-store approach for full automation.
8. Create one Pipeline job per service: "Pipeline script from SCM" → Git → this repo's
   URL → branch `Microservices` → Script Path `<service>/Jenkinsfile`. `pollSCM` inside
   each Jenkinsfile handles triggering; no webhook/job-level trigger config needed. Run
   each job manually once after creation (pollSCM only starts firing after a job's first
   build registers the trigger).

## 8. Docker Hub

- Personal free account is sufficient.
- Use an **access token** (Account Settings → Security → New Access Token, Read & Write),
  never the account password, for `docker login`/the Jenkins credential/the k8s pull
  secret.
- Image naming: `<dockerhub-username>/<service-name>`, tagged with the Jenkins build
  number plus a floating `latest`.
- `kind` pulls straight from Docker Hub on `kubectl apply` (no `kind load docker-image`
  needed) since Docker Hub is a real registry reachable from the cluster - simpler than
  the private-local-registry pattern from the Docker training material.

## 9. Implementation checklist (what's left)

- [x] `auth-service` - Dockerfile, Jenkinsfile (Secret Scan + Build/Test/Docker-Build
      verified in a real Jenkins run), k8s manifests.
- [ ] `employee-service`, `workflow-service` - same pattern as auth-service, pointed at
      the same MySQL StatefulSet.
- [ ] `eureka-server`, `config-server` - same Java pattern; no database env vars needed;
      must be deployed and ready *before* other services can register/fetch config (rely
      on readiness probes + each service's built-in Spring Cloud Config retry/timeout,
      not manual ordering).
- [ ] `api-gateway` - same Java pattern; Service type `NodePort` (`nodePort: 30080`)
      instead of ClusterIP, since it's the browser-facing entry point.
- [ ] `audit-service` - Node/Express Dockerfile pattern from §5.1; needs a MongoDB env var
      pointed at `mongodb://mongo:27017/eop_audit` (confirm the actual env var name in its
      source) and a Kafka bootstrap env var.
- [ ] `client` - React/Vite + nginx Dockerfile pattern from §5.1; Service type `NodePort`
      (`nodePort: 30090`); needs an nginx reverse-proxy config for `/api`→api-gateway.
- [ ] `platform/mongo.yaml`, `platform/kafka.yaml`, and a `mongo-secret` in
      `platform/secrets.yaml` - written but not yet created.
- [ ] Once every service pipeline exists and deploys cleanly, smoke-test the whole thing
      end to end through the client's NodePort URL, same as the manual `HOW_TO_RUN.md`
      flow today.

## 10. Acceptance criteria

A service is "done" when, from a clean `git push` to the `Microservices` branch:
1. Its Jenkins job auto-triggers within 5 minutes (or is manually triggered for the demo).
2. The Secret Scan stage passes (no real secrets committed).
3. Build & Test passes against the actual test suite (not skipped).
4. A new image tag appears on Docker Hub.
5. `kubectl get pods -n eop` shows the service's pod `Running`/`Ready` with the new image
   digest.
6. The service is reachable in-cluster at `http://<service-name>:<port>` from another pod
   (verify via `kubectl exec` + `curl`, or through the gateway once it exists) and, for
   `api-gateway`/`client`, from the browser at `localhost:30080`/`localhost:30090`.
