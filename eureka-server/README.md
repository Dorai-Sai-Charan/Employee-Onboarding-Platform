# eureka-server

Service registry (Netflix Eureka) for the Employee Onboarding Platform microservices.
Every other service (api-gateway, auth-service, employee-service, workflow-service,
audit-service) registers itself here on startup and discovers its peers through it —
this is what lets `lb://<service-name>` URIs and `@FeignClient(name = "...")` resolve
to a live instance instead of a hardcoded host:port.

- Port: `8761`
- Dashboard: http://localhost:8761
- Package: `com.eop.discovery`

## Startup order

**This must be the FIRST service started**, before config-server and before any of
the business services. Nothing else can register or discover peers until this is up.

```
cd eureka-server
mvn spring-boot:run
```

Self-preservation mode is disabled (`eureka.server.enableSelfPreservation: false`) and
the eviction interval is shortened to 5s, which is appropriate for local development
(stale/killed instances drop out of the registry quickly) but should be reconsidered
before running this configuration in production.
