# Ansible extension point

This training deployment intentionally keeps Kubernetes resources in YAML and Jenkins as the CI/CD orchestrator. Ansible is reserved for repeatable host setup, not application deployment.

A future WSL/Ubuntu setup playbook should install Docker Engine, kubectl, kind, JDK 17, Maven, Node.js, gitleaks and Jenkins, and must accept versions and credentials through encrypted variables (Ansible Vault). Do not place kubeconfigs, Docker tokens, or generated Secrets in this repository.

Responsibility split:

- Jenkins: checkout, scans, tests, image build/push, rollout verification.
- Docker: reproducible application packaging.
- Kubernetes: runtime orchestration and health management.
- Ansible: repeatable machine/tool installation and host configuration.
