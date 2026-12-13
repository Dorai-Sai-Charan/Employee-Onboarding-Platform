# WSL + Jenkins + Docker Hub + kind Implementation Guide

This guide starts from a Windows machine with WSL2 and Ubuntu and finishes with the complete Employee Onboarding and Access Provisioning Platform running in Kubernetes.

The implementation uses:

- WSL2 Ubuntu as the execution environment
- Docker Engine inside WSL
- Jenkins running inside WSL
- Docker Hub as the image registry
- kind as the local Kubernetes cluster
- One Kubernetes namespace: `eop`
- Eight application pipelines, one per deployable repository component
- MySQL, MongoDB, and Kafka provisioned once as Kubernetes workloads

SonarQube, mailing notifications, Prometheus, Grafana, and other observability platforms are intentionally outside this milestone.

---

## 1. Target architecture

```text
GitHub: Microservices branch
          |
          v
Jenkins in WSL Ubuntu
          |
          +--> Checkout
          +--> Gitleaks scan
          +--> Maven/npm/frontend validation
          +--> Docker build
          +--> Docker Hub push
          +--> kubectl apply
          +--> rollout verification
          |
          v
Docker Hub
          |
          v
kind cluster: eop-kind
          |
          v
Namespace: eop
  |
  +-- MySQL StatefulSet + Service       mysql:3306
  +-- MongoDB StatefulSet + Service     mongo:27017
  +-- Kafka Deployment + Service        kafka:9092
  +-- Eureka Deployment + Service       eureka-server:8761
  +-- Config Server Deployment          config-server:8888
  +-- Auth Service Deployment            auth-service:8081
  +-- Employee Service Deployment        employee-service:8082
  +-- Workflow Service Deployment        workflow-service:8083
  +-- Audit Service Deployment           audit-service:5001
  +-- API Gateway NodePort               localhost:30080
  +-- React Client NodePort               localhost:30090
```

### Important database and messaging behavior

The application containers connect to Kubernetes Service DNS names. No manual database host corrections are required after deployment:

| Dependency | Kubernetes DNS name | Port | Used by |
|---|---|---:|---|
| MySQL | `mysql` | 3306 | Auth, Employee, Workflow |
| MongoDB | `mongo` | 27017 | Audit Service |
| Kafka | `kafka` | 9092 | Java services and Audit Service |
| Eureka | `eureka-server` | 8761 | Discoverable application services |
| Config Server | `config-server` | 8888 | Java services and Gateway |

The Kubernetes manifests already inject these values. The application services do not use `localhost` for their Kubernetes dependencies.

---

## 2. Required pipelines

Create eight Jenkins Pipeline jobs. All jobs use the same repository and branch; only the Script Path changes.

Repository URL:

```text
https://github.com/Dorai-Sai-Charan/Employee-Onboarding-and-Access-Provisioning-Platform.git
```

Branch:

```text
*/Microservices
```

| Job | Script Path | Build command |
|---|---|---|
| `eop-eureka-server` | `eureka-server/Jenkinsfile` | `mvn -B clean test` |
| `eop-config-server` | `config-server/Jenkinsfile` | `mvn -B clean test` |
| `eop-auth-service` | `auth-service/Jenkinsfile` | `mvn -B clean test` |
| `eop-employee-service` | `employee-service/Jenkinsfile` | `mvn -B clean test` |
| `eop-workflow-service` | `workflow-service/Jenkinsfile` | `mvn -B clean test` |
| `eop-audit-service` | `audit-service/Jenkinsfile` | `npm ci && npm test` |
| `eop-api-gateway` | `api-gateway/Jenkinsfile` | `mvn -B clean test` |
| `eop-client` | `client/Jenkinsfile` | `npm ci && npm run lint && npm run build` |

The optional root `Jenkinsfile` can validate and build the whole monorepo, but the eight service jobs are the authoritative deployment model.

---

## 3. Install and verify WSL Ubuntu

Open Ubuntu WSL and verify the operating system:

```bash
uname -a
cat /etc/os-release
```

Verify required commands:

```bash
which git
which docker
which docker-compose
which kubectl
which kind
which java
which mvn
which node
which npm
which gitleaks
which ansible
```

The required tools are:

- Git
- Docker Engine
- Docker Compose plugin
- kubectl
- kind
- Java 17
- Java 21 for Jenkins
- Maven
- Node.js 20 or later
- npm
- Gitleaks
- Ansible is optional for this milestone and is not used to deploy application workloads

Check versions:

```bash
git --version
docker --version
docker compose version
kubectl version --client
kind version
java -version
mvn -version
node --version
npm --version
gitleaks version
ansible --version
```

Do not install a second Docker daemon if `docker info` already succeeds.

```bash
docker info
docker run --rm hello-world
```

If Docker is unavailable, stop and fix Docker/WSL integration before continuing. Do not run destructive Docker or WSL reset commands.

---

## 4. Install Java, Maven, Node.js, kind, kubectl, and Gitleaks

Use the official installation method appropriate for your Ubuntu version. The following packages are required for Java and Maven:

```bash
sudo apt update
sudo apt install -y git curl unzip ca-certificates openjdk-17-jdk openjdk-21-jdk maven
```

Install Node.js 20 or later inside WSL. After installation, verify:

```bash
node --version
npm --version
```

Install kubectl and kind using their official Linux installation instructions. Verify:

```bash
kubectl version --client
kind version
```

Install the Linux Gitleaks binary and verify:

```bash
gitleaks version
```

Jenkins must run with Java 21. The services target Java 17 and are built from Java/Maven images using the service Dockerfiles.

---

## 5. Clone the repository in WSL

Choose a Linux-side workspace if possible:

```bash
mkdir -p ~/workspace
cd ~/workspace
git clone --branch Microservices \
  https://github.com/Dorai-Sai-Charan/Employee-Onboarding-and-Access-Provisioning-Platform.git
cd Employee-Onboarding-and-Access-Provisioning-Platform
```

Verify:

```bash
git branch --show-current
git status
```

Expected branch:

```text
Microservices
```

If you keep working from the Windows-mounted path under `/mnt/c`, use the equivalent Linux path in every command. Do not pass `C:\...` paths to Bash.

---

## 6. Start the kind cluster

Create the cluster once from the repository root:

```bash
kind create cluster \
  --name eop-kind \
  --config platform/kind-cluster.yaml
```

Verify the context and nodes:

```bash
kubectl config current-context
kubectl get nodes
```

The intended context is normally:

```text
kind-eop-kind
```

Do not change Kubernetes context automatically if another cluster is currently selected. Confirm the context before applying resources.

---

## 7. Bootstrap databases, Kafka, namespace, and runtime configuration

Run the platform bootstrap script:

```bash
cd platform
chmod +x setup.sh
./setup.sh
```

The script creates or applies:

1. Namespace `eop`
2. ConfigMap `eop-runtime-config`
3. MySQL StatefulSet and Service
4. MongoDB StatefulSet and Service
5. Kafka Deployment and Service
6. Runtime Kubernetes Secrets
7. Docker Hub image-pull Secret

For this local demo, use the following non-empty demo-only values. These are intentionally not production credentials and must not be reused in a real environment:

```bash
export MYSQL_USER=eop_app
export MYSQL_PASSWORD='demo-mysql-password'
export JWT_SECRET='demo-jwt-secret-change-me-32chars'
export GATEWAY_INTERNAL_SECRET='demo-gateway-secret'
./setup.sh
```

These values are created by the developer; they are not obtained from GitHub. The script stores them in Kubernetes Secrets and does not commit them to the repository. Do not use blank values. If the MySQL PVC already exists, keep using the same `MYSQL_PASSWORD` that was used during the first MySQL initialization, because MySQL does not change an initialized database password merely because the Kubernetes Secret changes.

The script separately prompts for a Docker Hub username and Docker Hub access token. Those credentials create the Kubernetes `dockerhub-pull-secret`; they are different from the application secrets above. Jenkins also needs the Docker Hub access token in the Jenkins credential `dockerhub-credentials` to push images.

The setup script waits for MySQL readiness. MongoDB and Kafka also have readiness probes and must become Ready before the application workloads are expected to operate correctly.

Verify infrastructure:

```bash
kubectl get namespace eop
kubectl get pods -n eop
kubectl get services -n eop
kubectl get pvc -n eop
```

Expected infrastructure services:

```text
mysql
mongo
kafka
```

### Why no database correction is needed later

The Kubernetes Deployment manifests explicitly configure application dependencies:

- Java datasource URL points to `mysql:3306/eop_core`
- Java Kafka bootstrap points to `kafka:9092`
- Audit service MongoDB URL points to `mongodb://mongo:27017`
- Audit service Kafka brokers point to `kafka:9092`
- Eureka URL points to `http://eureka-server:8761/eureka/`
- Config Server URL points to `http://config-server:8888`

Therefore, after the infrastructure bootstrap is complete, a newly pulled application image automatically connects to the Kubernetes-managed dependencies through Service DNS.

Do not change application database URLs to pod IP addresses. Pod IP addresses are temporary; Kubernetes Service names are stable.

---

## 8. Configure Jenkins in WSL

Install Jenkins using the official Ubuntu package instructions and Java 21. Jenkins should run inside the same WSL distribution as Docker and kind.

Start and enable Jenkins:

```bash
sudo systemctl enable jenkins
sudo systemctl start jenkins
sudo systemctl status jenkins
```

Open Jenkins from Windows:

```text
http://localhost:8080
```

Make sure the Jenkins process can access Docker:

```bash
sudo usermod -aG docker jenkins
sudo systemctl restart jenkins
```

Verify that the Jenkins user can access the kind kubeconfig. The exact method depends on the Jenkins installation, but Jenkins must be able to run:

```bash
kubectl get pods -n eop
```

Do not commit kubeconfig files to Git.

### Install Jenkins plugins

Install:

- Git
- Pipeline
- Credentials Binding
- JUnit
- Timestamper
- Workspace Cleanup

No SonarQube plugin is required.

### Create Docker Hub credential

In Jenkins, create:

```text
Credential type: Username with password
ID: dockerhub-credentials
Username: Docker Hub username
Password: Docker Hub read/write access token
```

The token is used for:

```bash
docker login --password-stdin
```

Do not place the Docker Hub username, password, or token in a Jenkinsfile.

### GitHub SCM credentials

Because the repository is public, GitHub credentials are not required for SCM checkout.

If the repository becomes private, create a separate GitHub credential and select it in the Pipeline SCM configuration.

Gitleaks does not need GitHub credentials. It scans the files already checked out in the Jenkins workspace.

---

## 9. Create the Jenkins jobs

For each of the eight services:

1. Select **New Item**.
2. Choose **Pipeline**.
3. Enter the job name.
4. Under **Pipeline**, select **Pipeline script from SCM**.
5. Select **Git**.
6. Enter:

```text
https://github.com/Dorai-Sai-Charan/Employee-Onboarding-and-Access-Provisioning-Platform.git
```

7. Set the branch to:

```text
*/Microservices
```

8. Set the Script Path to the service-specific path.
9. Enable polling using the Jenkinsfile trigger:

```groovy
pollSCM('H/5 * * * *')
```

10. Save the job.
11. Start the first build manually.

The first build should be manually triggered because SCM polling is not useful until Jenkins has registered the job and performed an initial build.

---

## 10. First pipeline execution order

Run the first builds in this order:

```text
1. eop-eureka-server
2. eop-config-server
3. eop-auth-service
4. eop-employee-service
5. eop-workflow-service
6. eop-audit-service
7. eop-api-gateway
8. eop-client
```

Each Java pipeline performs:

```bash
mvn -B clean test
docker build ...
docker push ...
kubectl apply ...
kubectl rollout status ...
```

The audit service pipeline performs:

```bash
npm ci
npm test
docker build ...
docker push ...
kubectl apply ...
kubectl rollout status ...
```

The client pipeline performs:

```bash
npm ci
npm run lint
npm run build
docker build ...
docker push ...
kubectl apply ...
kubectl rollout status ...
```

A failed build or test must stop the pipeline before Docker push and deployment.

---

## 11. What happens when a pipeline is rerun

Assume the auth pipeline is build 42 and the Git commit is `a1b2c3d`.

Jenkins builds:

```text
dockerhub-user/auth-service:42-a1b2c3d
```

Jenkins pushes that exact tag to Docker Hub.

Jenkins then substitutes the image placeholder in:

```text
auth-service/k8s/deployment.yaml
```

and applies the Deployment.

Kubernetes then:

1. Reads the new immutable image tag.
2. Pulls it from Docker Hub.
3. Starts a new pod.
4. Injects database and messaging configuration.
5. Runs the readiness probe.
6. Sends traffic only after the pod becomes Ready.
7. Terminates the previous pod after the rolling update succeeds.

The new pod automatically uses:

```text
mysql:3306
mongo:27017
kafka:9092
```

No database URL changes are required between pipeline executions.

---

## 12. Docker Hub image pulling from kind

The kind node pulls images from Docker Hub using the Kubernetes Secret:

```text
dockerhub-pull-secret
```

The setup script creates this Secret interactively if it does not exist.

For public Docker Hub images, the pull Secret is still acceptable and keeps the configuration consistent. For private Docker Hub repositories, the Secret is required.

The implementation does not use `kind load docker-image` because the intended workflow is:

```text
Jenkins -> Docker Hub -> kind pulls from Docker Hub
```

Do not use `latest` as the deployment tag. Immutable tags make rollout history and rollback reliable.

---

## 13. Verify the complete application

Check every pod:

```bash
kubectl get pods -n eop -o wide
```

Check Services:

```bash
kubectl get services -n eop
```

Check Deployments:

```bash
kubectl get deployments -n eop
```

Check rollout status:

```bash
for service in eureka-server config-server auth-service employee-service workflow-service audit-service api-gateway client; do
  kubectl rollout status "deployment/$service" -n eop --timeout=180s
done
```

Check the client:

```bash
curl --fail http://localhost:30090/healthz
```

Check the gateway:

```bash
curl --fail http://localhost:30080/actuator/health
```

Check logs:

```bash
kubectl logs deployment/auth-service -n eop
kubectl logs deployment/employee-service -n eop
kubectl logs deployment/workflow-service -n eop
kubectl logs deployment/audit-service -n eop
kubectl logs deployment/api-gateway -n eop
```

If a pod is not Ready:

```bash
kubectl describe pod <pod-name> -n eop
kubectl get events -n eop --sort-by=.lastTimestamp
```

Check infrastructure first:

```bash
kubectl get pods -n eop -l app=mysql
kubectl get pods -n eop -l app=mongo
kubectl get pods -n eop -l app=kafka
```

---

## 14. Rollback

View rollout history:

```bash
kubectl rollout history deployment/auth-service -n eop
```

Rollback to the previous image:

```bash
kubectl rollout undo deployment/auth-service -n eop
kubectl rollout status deployment/auth-service -n eop --timeout=180s
```

Use the repository helper:

```bash
./scripts/rollback-k8s.sh auth-service
```

Rollback to a specific revision:

```bash
./scripts/rollback-k8s.sh auth-service 2
```

Verify the service after rollback:

```bash
kubectl get pods -n eop
kubectl logs deployment/auth-service -n eop
```

Database schema changes are not automatically rolled back by Kubernetes. The current demo uses Hibernate schema updates, so application image changes should remain compatible with the existing shared schema.

---

## 15. Rebuild only one service

After the initial platform is running, individual services can be deployed independently.

For example, after changing only the workflow service:

1. Push the change to `Microservices`.
2. Jenkins detects the change or start the workflow job manually.
3. Jenkins runs workflow tests.
4. Jenkins builds and pushes a new workflow image.
5. Jenkins updates only the workflow Deployment.
6. MySQL, MongoDB, Kafka, Eureka, Config Server, and other services remain running.

This is the main reason infrastructure is separated from application pipelines.

---

## 16. Clean rebuild of the local kind environment

Use this only when intentionally resetting the local training cluster and its data:

```bash
kind delete cluster --name eop-kind
kind create cluster --name eop-kind --config platform/kind-cluster.yaml
cd platform
./setup.sh
```

Deleting the kind cluster deletes the local Kubernetes database volumes and application workloads. Docker Hub images and GitHub source remain unaffected.

Do not run this during a normal pipeline rerun.

---

## 17. Final success criteria

The implementation is working when:

- WSL Docker is healthy.
- The active Kubernetes context is `kind-eop-kind`.
- Namespace `eop` exists.
- MySQL is Ready at Service `mysql:3306`.
- MongoDB is Ready at Service `mongo:27017`.
- Kafka is Ready at Service `kafka:9092`.
- Eureka and Config Server are Ready.
- All application pods are Ready.
- Client is reachable at `http://localhost:30090`.
- Gateway is reachable at `http://localhost:30080`.
- Every pipeline uses an immutable image tag.
- Docker Hub contains the image tag deployed by Kubernetes.
- `kubectl rollout status` passes.
- A controlled rollback succeeds.

The database and Kafka connection values are supplied by Kubernetes manifests and Service DNS. No manual database configuration correction should be needed after a clean bootstrap.

---

## 18. Next steps after bootstrap

After `./setup.sh` completes successfully:

```bash
kubectl config use-context kind-eop-kind
kubectl get pods -n eop
kubectl get services -n eop
```

Wait until the infrastructure is Ready:

```bash
kubectl get pods -n eop -w
```

Then verify Jenkins access:

```bash
sudo -u jenkins docker info
sudo -u jenkins kubectl get pods -n eop
```

Create the Jenkins credential:

```text
ID: dockerhub-credentials
Type: Username with password
Username: Docker Hub username
Password: Docker Hub access token
```

Create the eight Pipeline jobs using the repository URL, `*/Microservices` branch, and the service-specific Jenkinsfile paths described earlier in this guide. Run the first builds in this order:

```text
1. eureka-server
2. config-server
3. auth-service
4. employee-service
5. workflow-service
6. audit-service
7. api-gateway
8. client
```

After the pipelines deploy the application images, verify:

```bash
kubectl get pods -n eop -o wide
curl --fail http://localhost:30090/healthz
curl --fail http://localhost:30080/actuator/health
```
