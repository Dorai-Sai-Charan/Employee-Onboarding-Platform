# config-server

Centralized configuration server (Spring Cloud Config, native/filesystem backend — no
git backend involved) for the Employee Onboarding Platform microservices.

- Port: `8888`
- Package: `com.eop.config`
- Config repo: `src/main/resources/config-repo/` (one YAML per downstream service, served
  at `GET http://localhost:8888/{service-name}/default`)

## Startup order

Must start **after eureka-server** (8761) and **before** the business services
(auth-service, employee-service, workflow-service, api-gateway) that pull their
configuration from it. audit-service (Node) is intentionally out of scope — see below.

```
cd config-server
mvn spring-boot:run
```

## How downstream services consume this

Each Java service opts in via modern Spring Boot 3 config import — no legacy
`bootstrap.yml` and no `spring-cloud-starter-bootstrap` dependency anywhere in this
project:

```yaml
spring:
  config:
    import: "optional:configserver:http://localhost:8888"
```

The `optional:` prefix means a service still starts (falling back to its own local
`application.yml` defaults) even if config-server is down — important since services
are frequently started/stopped independently during local development.

## Ownership note

The files under `config-repo/` are placeholders only:
`auth-service.yml`, `employee-service.yml`, `workflow-service.yml`, `api-gateway.yml`.
Each is owned and filled in by that service's own build step (datasource, Kafka,
Resilience4j instance names, etc. — see `docs/MICROSERVICES_UPGRADE_PLAN.md` and
`CONTRACTS.md` §9/§10). This module only guarantees the directory exists and is
wired onto the classpath so config-server itself builds and serves cleanly.

`audit-service` (Node/Express) deliberately does **not** integrate with config-server:
Spring Cloud Config's protocol is Java/HTTP-config-object oriented, and adding a Node
config-client just to read a handful of YAML values isn't worth the complexity at this
project's scale. It keeps using its own `.env` file. This is a deliberate scope
decision, not an oversight.
