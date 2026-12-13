# CI/CD setup

The repository supports the authoritative per-service Jenkins jobs from `docs/CICD_IMPLEMENTATION_BRIEF.md` and an optional root pipeline.

## Prerequisites

Install Docker Engine, kind, kubectl, OpenJDK 17, Maven, Node.js 20+, npm, gitleaks, and Jenkins in the same WSL distribution. Jenkins needs the Git, Pipeline, Credentials Binding, Timestamper, JUnit and Workspace Cleanup plugins.

Create a Jenkins **Username with password** credential named `dockerhub-credentials`; the password must be a Docker Hub read/write access token. Do not put the username or token in Git.

## Jobs

Create one Pipeline job per component, using the shared repository and `Microservices` branch. Set Script Path to `<component>/Jenkinsfile`. The jobs poll SCM every five minutes and must be triggered once manually before polling is active. Jenkins needs Docker access and a kubeconfig for the kind cluster.

The root `Jenkinsfile` is suitable for a whole-platform run. Set `DEPLOY_TO_K8S=true` only on a Jenkins agent that has registry and cluster access; the per-service jobs deploy independently and verify rollout status.

## Delivery contract

Every image is tagged `${BUILD_NUMBER}-${GIT_COMMIT[0:7]}` and the exact tag pushed by CI is substituted into Kubernetes manifests. `latest` is not deployed. Secret scanning runs before builds; test or lint failure stops the pipeline.

Pipeline flow: checkout → gitleaks → Java/Node/frontend validation → Docker build → registry push → Kubernetes apply → rollout verification → smoke test. Jenkins logs must not contain credentials; `withCredentials` masks them.
