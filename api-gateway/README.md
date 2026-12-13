# api-gateway

Spring Cloud Gateway (reactive/WebFlux) fronting all client traffic on **port 9000**. Validates
JWTs once (shared `jwt.secret` with auth-service), injects `X-User-*`/`X-Gateway-Secret`
identity headers for downstream services, rate-limits per user+endpoint (Bucket4j), and routes
to each service via Eureka (`lb://...`) with a Resilience4j circuit breaker per route.

See `CONTRACTS.md` §1 (ports), §2 (headers), §5 (route table), §9 (circuit breaker names) for
the authoritative cross-service contract this module implements.

## Startup order

This module's route table references every other service by its Eureka name, and its JWT
validation depends on auth-service issuing tokens with the same shared secret. **Start it
LAST**, after everything it routes to is already registered:

1. `eureka-server` (:8761)
2. `config-server` (:8888)
3. `auth-service` (:8081)
4. `employee-service` (:8082)
5. `workflow-service` (:8083)
6. `audit-service` (:5001, Node - renamed from `server-node`)
7. **`api-gateway` (:9000)** - start this last

Once it's up, all client traffic should go through `http://localhost:9000` (or Apache on
`:8000` in front of it) rather than hitting any individual service port directly.

## Run

```
mvn spring-boot:run
```

or, after `mvn -q compile`/`mvn package`:

```
java -jar target/api-gateway-1.0-SNAPSHOT.jar
```

Config is loaded from this module's own `src/main/resources/application.yml` first, then
overlaid by `config-server`'s `config-repo/api-gateway.yml` if config-server is reachable
(`spring.config.import` uses the `optional:` prefix, so the gateway still starts with sane
local defaults if config-server is down).
