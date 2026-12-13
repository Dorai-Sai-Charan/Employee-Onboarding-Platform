# Employee Onboarding Platform — Microservices Upgrade Plan

## Version History

| Version | Date | Status | Focus |
|---------|------|--------|-------|
| 1.0 | 2026-08-18 | Current | 2 Services (monolithic Java + Node) |
| 2.0 | TBD | Planned | 4 Microservices + Spring Cloud stack |

---

## Executive Summary

This document outlines the evolution from a **2-service architecture** to a **4-microservice architecture**, introducing enterprise-grade resilience, security, and observability patterns using Spring Cloud technologies.

**Key Changes:**
- ✅ Split monolithic Java server into 3 independent microservices
- ✅ Introduce Spring Cloud API Gateway as single entry point + reverse proxy
- ✅ Add Eureka service registry for dynamic service discovery
- ✅ Add Spring Cloud Config Server for centralized configuration
- ✅ Replace Vite with Apache HTTP Server for static frontend serving
- ✅ Implement JWT authentication at gateway level (propagate identity downstream)
- ✅ Add 5 resilience patterns using Resilience4J (timeout, retry, fallback, circuit breaker, bulkhead)
- ✅ Implement dynamic routing based on headers/methods/paths
- ✅ Add API rate limiting using Bucket4J
- ✅ Kafka event streaming between all 4 microservices
- ✅ Shared MySQL database (recommended for this scale)

---

# Part 1: Architecture Overview

## Current State (2 Services)

```
┌─────────────────────────────────────────────────────────────────┐
│                       Vite Dev Server (:5173)                   │
│                      React Frontend (SPA)                       │
└────────────────────────┬────────────────────────────────────────┘
                         │ CORS calls
        ┌────────────────┴────────────────┐
        │                                 │
┌───────▼──────────────────┐     ┌────────▼──────────────┐
│  Java Spring Boot        │     │  Node.js/Express      │
│  Monolith (:8080)        │     │  Audit Service (:5001)│
│  MySQL (eop_core)        │     │  MongoDB (eop_audit)  │
│                          │     │                       │
│  • Authentication        │     │  • Audit logging      │
│  • Employee CRUD         │     │  • Email sending      │
│  • Tasks                 │     │  • Reminders          │
│  • Approvals             │     │                       │
│  • Access Requests       │     │  Kafka Consumer       │
│  • Dashboard             │     │  (eop-events topic)   │
│                          │     │                       │
│  Kafka Producer          │     │                       │
│  (eop-events topic)      │     │                       │
└──────────────────────────┘     └───────────────────────┘

  ↓ Event Publishing
  
  ┌──────────────────────────────────────┐
  │  Kafka Broker (:9092)                │
  │  Topic: eop-events                   │
  │  • AUDIT_LOG                         │
  │  • CREDENTIAL_EMAIL                  │
  │  • PASSWORD_RESET                    │
  │  • REMINDER                          │
  └──────────────────────────────────────┘
```

**Problems with current architecture:**
- ❌ Monolithic Java backend — hard to scale independently
- ❌ No API Gateway — Vite handles routing directly
- ❌ No centralized configuration
- ❌ No service discovery (hardcoded URLs)
- ❌ No resilience patterns (timeout, retry, circuit breaker)
- ❌ No rate limiting
- ❌ Authentication not centralized at gateway

---

## Target State (4 Services + Spring Cloud Stack)

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                      Apache HTTP Server (:8000)                             │
│              (Serves static React build + reverse proxy to Gateway)         │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  /api/* → :9000  |  /audit-api/* → :9000 (Gateway routes internally)       │
└────────┬─────────────────────────────────────────────────────────────────────┘
         │
         ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│           Spring Cloud API Gateway (:9000)                                  │
│  ┌─────────────────────────────────────────────────────────────────┐       │
│  │  Single Entry Point                                             │       │
│  │  • JWT Authentication & Identity Propagation                   │       │
│  │  • Dynamic Routing (header/method/path/traffic-weight based)   │       │
│  │  • Rate Limiting (Bucket4J) — per user/endpoint                │       │
│  │  • Resilience: timeout, retry, circuit breaker                 │       │
│  │  • Service Discovery via Eureka                                │       │
│  │  • Routes to 3 Java microservices + Node service               │       │
│  └─────────────────────────────────────────────────────────────────┘       │
└────┬──────────────────────────────────────────────────────────────┬─────────┘
     │                                                              │
     ├─ Routes based on path ──┬─────────────────────────────────────┤
     │                         │                                    │
┌────▼──────────┐    ┌─────────▼────────┐   ┌─────────────┐   ┌─────▼──────────┐
│Auth Service   │    │Employee Service  │   │Workflow Svc │   │Audit/Notif Svc │
│:8081          │    │:8082             │   │:8083        │   │:5001 (Node)    │
│               │    │                  │   │             │   │                │
│MySQL (users)  │    │MySQL (employees) │   │MySQL (tasks,│   │MongoDB (audit) │
│               │    │                  │   │approvals,   │   │                │
│ • Login       │    │ • Get employee   │   │access)      │   │ • Audit log    │
│ • JWT issuance│    │ • Update profile │   │             │   │ • Email        │
│ • Token verify│    │ • List employees │   │ • Tasks     │   │ • Reminders    │
│ • Pwd reset   │    │                  │   │ • Approvals │   │                │
│               │    │Kafka Consumer    │   │ • Access    │   │Kafka Consumer  │
│Kafka Producer │    │(EMPLOYEE_CREATED)│   │             │   │(All events)    │
└───────────────┘    │                  │   │Kafka Prod.  │   └────────────────┘
                     └──────────────────┘   │(WORKFLOW_*)│
                                            └─────────────┘

         All services register with Eureka (:8761)
         All services fetch config from Config Server (:8888)
         All communicate via Kafka (:9092, topic: eop-events)
         
         Shared MySQL Database (eop_core):
         ┌────────────────────────────────────────────────────────┐
         │  users (Auth Service owns)                             │
         │  employees (Employee Service owns)                     │
         │  tasks, approval_items, access_requests               │
         │    (Workflow Service owns)                             │
         └────────────────────────────────────────────────────────┘
```

---

# Part 2: Directory Structure (Reference: FTGO)

```
eop-platform/
├── docs/
│   ├── MICROSERVICES_UPGRADE_PLAN.md (this file)
│   ├── TECH_STACK.md
│   ├── SERVICE_ARCHITECTURE.md
│   └── ... (existing docs)
│
├── eureka-server/                    (NEW)
│   ├── pom.xml
│   ├── src/
│   │   └── main/
│   │       └── java/com/eop/discovery/
│   │           └── EurekaServerApplication.java
│   └── application.yml
│
├── config-server/                    (NEW)
│   ├── pom.xml
│   ├── src/
│   │   └── main/
│   │       └── java/com/eop/config/
│   │           └── ConfigServerApplication.java
│   ├── application.yml
│   └── config-repo/                  (Git repo for centralized config)
│       ├── auth-service.yml
│       ├── employee-service.yml
│       ├── workflow-service.yml
│       ├── audit-service.yml
│       └── api-gateway.yml
│
├── api-gateway/                      (NEW — replaces Vite for reverse proxy)
│   ├── pom.xml
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/eop/gateway/
│   │   │   │   ├── GatewayApplication.java
│   │   │   │   ├── auth/
│   │   │   │   │   ├── JwtAuthenticationFilter.java    (authenticate request)
│   │   │   │   │   ├── JwtTokenProvider.java           (verify JWT)
│   │   │   │   │   └── AuthenticationContext.java      (propagate identity)
│   │   │   │   ├── routing/
│   │   │   │   │   ├── DynamicRoutingConfig.java       (path-based routing)
│   │   │   │   │   └── TrafficWeightedRouter.java      (canary/A-B testing)
│   │   │   │   ├── resilience/
│   │   │   │   │   ├── CircuitBreakerConfig.java       (circuit breaker)
│   │   │   │   │   ├── RetryConfig.java                (retry logic)
│   │   │   │   │   ├── TimeoutConfig.java              (timeout)
│   │   │   │   │   ├── BulkheadConfig.java             (bulkhead isolation)
│   │   │   │   │   └── FallbackConfig.java             (fallback response)
│   │   │   │   └── ratelimit/
│   │   │   │       ├── RateLimitFilter.java            (Bucket4J)
│   │   │   │       └── RateLimitConfig.java
│   │   │   └── resources/
│   │   │       └── application.yml                     (fetched from config-server)
│   │   └── test/
│   └── Dockerfile
│
├── auth-service/                    (NEW — split from Java monolith)
│   ├── pom.xml
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/eop/auth/
│   │   │   │   ├── AuthServiceApplication.java
│   │   │   │   ├── controller/
│   │   │   │   │   └── AuthController.java             (login, token verify, pwd reset)
│   │   │   │   ├── service/
│   │   │   │   │   ├── AuthService.java                (auth business logic)
│   │   │   │   │   ├── JwtTokenProvider.java           (JWT generation/validation)
│   │   │   │   │   └── UserService.java                (user CRUD)
│   │   │   │   ├── entity/
│   │   │   │   │   └── User.java
│   │   │   │   ├── repository/
│   │   │   │   │   └── UserRepository.java
│   │   │   │   ├── kafka/
│   │   │   │   │   └── AuthEventProducer.java          (publish USER_CREATED, etc.)
│   │   │   │   └── exception/
│   │   │   │       └── ... (auth-specific exceptions)
│   │   │   └── resources/
│   │   │       └── bootstrap.yml                       (config server bootstrap)
│   │   └── test/
│   └── Dockerfile
│
├── employee-service/                (NEW — split from Java monolith)
│   ├── pom.xml
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/eop/employee/
│   │   │   │   ├── EmployeeServiceApplication.java
│   │   │   │   ├── controller/
│   │   │   │   │   └── EmployeeController.java         (get, update, list employees)
│   │   │   │   ├── service/
│   │   │   │   │   └── EmployeeService.java            (business logic)
│   │   │   │   ├── entity/
│   │   │   │   │   └── Employee.java
│   │   │   │   ├── repository/
│   │   │   │   │   └── EmployeeRepository.java
│   │   │   │   ├── kafka/
│   │   │   │   │   ├── EmployeeEventProducer.java      (publish EMPLOYEE_CREATED, etc.)
│   │   │   │   │   └── EmployeeEventConsumer.java      (consume from auth service)
│   │   │   │   ├── feign/
│   │   │   │   │   └── AuthServiceClient.java          (call auth service for user data)
│   │   │   │   └── exception/
│   │   │   └── resources/
│   │   │       └── bootstrap.yml
│   │   └── test/
│   └── Dockerfile
│
├── workflow-service/                (NEW — split from Java monolith)
│   ├── pom.xml
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/eop/workflow/
│   │   │   │   ├── WorkflowServiceApplication.java
│   │   │   │   ├── controller/
│   │   │   │   │   ├── TaskController.java
│   │   │   │   │   ├── ApprovalController.java
│   │   │   │   │   └── AccessRequestController.java
│   │   │   │   ├── service/
│   │   │   │   │   ├── TaskService.java
│   │   │   │   │   ├── ApprovalService.java
│   │   │   │   │   └── AccessRequestService.java
│   │   │   │   ├── entity/
│   │   │   │   │   ├── Task.java
│   │   │   │   │   ├── ApprovalItem.java
│   │   │   │   │   └── AccessRequest.java
│   │   │   │   ├── repository/
│   │   │   │   ├── kafka/
│   │   │   │   │   ├── WorkflowEventProducer.java      (publish TASK_CREATED, etc.)
│   │   │   │   │   └── WorkflowEventConsumer.java      (consume from other services)
│   │   │   │   ├── feign/
│   │   │   │   │   ├── EmployeeServiceClient.java
│   │   │   │   │   └── AuthServiceClient.java
│   │   │   │   └── exception/
│   │   │   └── resources/
│   │   │       └── bootstrap.yml
│   │   └── test/
│   └── Dockerfile
│
├── audit-service/ (Node.js)        (RENAMED from server-node)
│   ├── package.json
│   ├── server.js
│   ├── src/
│   │   ├── config/
│   │   │   ├── eureka.js            (Eureka client registration)
│   │   │   ├── kafka.js
│   │   │   └── db.js
│   │   ├── controllers/
│   │   ├── kafka/
│   │   │   └── eventConsumer.js      (consume from eop-events)
│   │   ├── routes/
│   │   ├── middleware/
│   │   │   └── auth.js              (verify JWT from gateway)
│   │   └── models/
│   ├── .env.example
│   ├── Dockerfile
│   └── docker-compose.yml
│
├── client/                          (React frontend — no changes)
│   ├── src/
│   ├── public/
│   ├── .env.production              (point to Apache :8000)
│   ├── .env.development             (point to Gateway :9000)
│   ├── vite.config.js
│   ├── package.json
│   └── dist/                        (built output for Apache)
│
├── database/
│   ├── schema.sql                   (shared across all 3 Java services)
│   └── start-mysql.ps1
│
├── docker-compose.yml               (NEW — orchestrate all services)
├── .gitignore
└── README.md
```

---

# Part 3: Service Specifications

## Service 1: Auth Service (:8081)

### Current Features
- ✓ User login with email/password
- ✓ JWT token issuance
- ✓ Password reset with temporary password

### NEW Features (Minimum)
- ✓ Token refresh endpoint (`/api/auth/refresh`)
- ✓ Token validation endpoint (`/api/auth/validate`)
- ✓ Session management (track active sessions)
- ✓ Multi-role support with validation (HR_ADMIN, MANAGER, IT, NEW_HIRE)
- ✓ Audit failed login attempts via Kafka event

### Database (MySQL — Shared)
```sql
-- Auth Service owns only the users table
users (user_id, email, password_hash, role, must_change_password, created_at)
-- Indices on email, role for fast lookups
```

### REST Endpoints
```
POST   /api/auth/login                → issues JWT
POST   /api/auth/refresh              → new JWT using refresh token
POST   /api/auth/validate             → verify JWT (for gateway validation)
POST   /api/auth/logout               → revoke token
POST   /api/auth/password-reset       → send reset email
PUT    /api/auth/password             → change password
GET    /api/auth/current-user         → return authenticated user info
```

### Kafka Events (Published)
```
USER_CREATED:
  {
    "type": "USER_CREATED",
    "payload": {
      "userId": 1,
      "email": "john@example.com",
      "role": "NEW_HIRE",
      "timestamp": "2024-01-15T10:30:00Z"
    }
  }

PASSWORD_RESET:
  {
    "type": "PASSWORD_RESET",
    "payload": {
      "userId": 1,
      "email": "john@example.com",
      "tempPassword": "TempPwd123!",
      "timestamp": "2024-01-15T10:30:00Z"
    }
  }

LOGIN_FAILED:
  {
    "type": "LOGIN_FAILED",
    "payload": {
      "email": "john@example.com",
      "reason": "INVALID_PASSWORD",
      "timestamp": "2024-01-15T10:30:00Z"
    }
  }
```

### Resilience Patterns Applied
| Pattern | Use Case | Configuration |
|---------|----------|---|
| **Timeout** | Database query slowdown | 2 seconds |
| **Retry** | Password hash computation | 3 attempts, exponential backoff |
| **Fallback** | If Kafka is down, log in-memory | Return success with warning |
| **Circuit Breaker** | Cache invalid tokens | Open after 5 failures |
| **Bulkhead** | Isolate login requests | Max 50 concurrent |

### Dependencies (pom.xml)
```xml
<!-- Spring Cloud & Microservices -->
<spring-cloud-starter-netflix-eureka-client>
<spring-cloud-starter-config>
<spring-kafka>
<spring-boot-starter-security>
<spring-boot-starter-data-jpa>
<spring-boot-starter-web>

<!-- Resilience & Observability -->
<io.github.resilience4j:resilience4j-spring-boot3>
<io.github.resilience4j:resilience4j-kafka>
<io.jsonwebtoken:jjwt>
<org.springframework.boot:spring-boot-starter-actuator>

<!-- Database -->
<mysql:mysql-connector-java>
<org.projectlombok:lombok>
```

---

## Service 2: Employee Service (:8082)

### Current Features
- ✓ Create employee
- ✓ Profile completion (phone, address, emergency contact)
- ✓ Get employee by ID
- ✓ Update employee profile

### NEW Features (Minimum)
- ✓ List employees with pagination & filtering
- ✓ Employee status lifecycle (NOT_STARTED → IN_PROGRESS → COMPLETED)
- ✓ Search employees by name/email/department
- ✓ Bulk employee import (CSV)
- ✓ Employee hierarchy (reporting manager)

### Database (MySQL — Shared)
```sql
-- Employee Service owns employees table
employees (
  employee_id, user_id, full_name, department, manager_user_id,
  status, profile_completion_pct, phone, address,
  emergency_contact_name, emergency_contact_phone, created_at
)
```

### REST Endpoints
```
POST   /api/employees                 → create new employee
GET    /api/employees/{id}            → get employee by ID
PUT    /api/employees/{id}            → update employee profile
GET    /api/employees                 → list with pagination & filters
GET    /api/employees/search          → search by name/email/dept
POST   /api/employees/bulk-import     → CSV upload
GET    /api/employees/{id}/hierarchy  → reporting chain
PUT    /api/employees/{id}/status     → change status
```

### Kafka Events (Published)
```
EMPLOYEE_CREATED:
  {
    "type": "EMPLOYEE_CREATED",
    "payload": {
      "employeeId": 1,
      "userId": 1,
      "fullName": "John Doe",
      "email": "john@example.com",
      "department": "Engineering",
      "timestamp": "2024-01-15T10:30:00Z"
    }
  }

PROFILE_UPDATED:
  {
    "type": "PROFILE_UPDATED",
    "payload": {
      "employeeId": 1,
      "fieldsUpdated": ["phone", "address"],
      "profileCompletionPct": 75,
      "timestamp": "2024-01-15T10:30:00Z"
    }
  }

STATUS_CHANGED:
  {
    "type": "EMPLOYEE_STATUS_CHANGED",
    "payload": {
      "employeeId": 1,
      "oldStatus": "NOT_STARTED",
      "newStatus": "IN_PROGRESS",
      "timestamp": "2024-01-15T10:30:00Z"
    }
  }
```

### Consumes Kafka Events
```
USER_CREATED → create employee record (linking user_id)
```

### Resilience Patterns Applied
| Pattern | Use Case | Configuration |
|---------|----------|---|
| **Timeout** | Bulk import processing | 30 seconds |
| **Retry** | Calling Auth Service via Feign | 3 attempts with delay |
| **Fallback** | Cache employee data on Kafka failure | Return stale from cache |
| **Circuit Breaker** | Auth Service unavailable | 10 failures = open circuit |
| **Bulkhead** | Isolate bulk import from read queries | 2 thread pools |

### External Service Calls (via Feign + Resilience4J)
```java
@FeignClient(
  name = "auth-service",
  url = "${auth.service.url}",
  fallback = AuthServiceClientFallback.class
)
@CircuitBreaker(name = "auth-service")
@Retry(name = "auth-service")
@Timeout(name = "auth-service")
public interface AuthServiceClient {
  @GetMapping("/api/auth/users/{userId}")
  User getUserById(@PathVariable Long userId);
}
```

---

## Service 3: Workflow Service (:8083)

### Current Features
- ✓ Create/update tasks
- ✓ Task status tracking (PENDING → IN_PROGRESS → COMPLETED)
- ✓ Manager approvals (PENDING → APPROVED/REJECTED)
- ✓ IT access requests (PENDING → GRANTED)
- ✓ Dashboard (completion metrics)

### NEW Features (Minimum)
- ✓ Task assignment to specific users
- ✓ Approval escalation (if pending > 5 days, notify manager's manager)
- ✓ Access request categorization (Email, VPN, AD, etc.)
- ✓ Workflow SLA tracking (days to approval)
- ✓ Batch task creation for new hires

### Database (MySQL — Shared)
```sql
-- Workflow Service owns tasks, approval_items, access_requests tables
tasks (task_id, employee_id, task_name, owner_role, status, due_date, ...)
approval_items (approval_id, employee_id, manager_user_id, status, ...)
access_requests (access_id, employee_id, item_name, status, ...)
```

### REST Endpoints
```
POST   /api/tasks                     → create task
GET    /api/tasks/{id}                → get task
PUT    /api/tasks/{id}                → update task status
GET    /api/tasks                     → list tasks (with filters)
POST   /api/tasks/batch               → bulk create

POST   /api/approvals                 → create approval request
GET    /api/approvals/{id}            → get approval
PUT    /api/approvals/{id}/decision   → approve/reject
GET    /api/approvals                 → list pending approvals
PUT    /api/approvals/{id}/escalate   → escalate if overdue

POST   /api/access-requests           → request access
GET    /api/access-requests/{id}      → get request
PUT    /api/access-requests/{id}/grant → grant access
GET    /api/access-requests           → list pending requests
```

### Kafka Events (Published)
```
TASK_CREATED, TASK_STATUS_CHANGED, TASK_COMPLETED
APPROVAL_CREATED, APPROVAL_DECIDED, APPROVAL_ESCALATED
ACCESS_REQUEST_CREATED, ACCESS_GRANTED
```

### Consumes Kafka Events
```
EMPLOYEE_CREATED → auto-create standard task checklist
EMPLOYEE_STATUS_CHANGED → adjust task priorities
```

### Resilience Patterns Applied
| Pattern | Use Case | Configuration |
|---------|----------|---|
| **Timeout** | Approval decision processing | 5 seconds |
| **Retry** | Calling Employee Service | 3 attempts |
| **Fallback** | Cache workflow templates on error | Return cached checklist |
| **Circuit Breaker** | Employee Service failure | 5 failures = open |
| **Bulkhead** | Separate approval from task operations | 2 thread pools |

---

## Service 4: Audit & Notification Service (:5001 — Node.js)

### Current Features
- ✓ Record audit log entries
- ✓ Send credential emails
- ✓ Send password reset emails
- ✓ Send reminder notifications

### NEW Features (Minimum)
- ✓ Notification history tracking (email delivery status)
- ✓ Retry failed email deliveries (exponential backoff)
- ✓ Slack integration for critical alerts
- ✓ Email template customization
- ✓ Multi-channel notifications (email, SMS placeholders)

### Database (MongoDB — Own)
```javascript
// Audit Service owns these collections
db.audit_logs              // one entry per action
db.notifications           // track email delivery status
db.notification_templates  // email templates
db.slack_messages          // integration logs
```

### REST Endpoints
```
GET    /api/audit-log                 → list audit entries (with filters)
GET    /api/audit-log/employee/{id}   → audit trail for employee
GET    /api/notifications             → list notifications (status)
GET    /api/notifications/{id}/retry  → manual retry failed email
POST   /api/slack/alert               → send Slack message (internal)
```

### Kafka Events (Consumed from `eop-events` topic)
```
AUDIT_LOG, CREDENTIAL_EMAIL, PASSWORD_RESET, REMINDER
USER_CREATED, EMPLOYEE_CREATED, PROFILE_UPDATED
TASK_CREATED, TASK_STATUS_CHANGED
APPROVAL_DECIDED, ACCESS_GRANTED
LOGIN_FAILED
```

### Resilience Patterns Applied (via Node.js patterns)
| Pattern | Use Case | Configuration |
|---------|----------|---|
| **Timeout** | Email send via SMTP | 10 seconds |
| **Retry** | Failed email delivery | 3 attempts, exponential backoff |
| **Fallback** | MongoDB down, queue to file system | Write to /tmp until DB back |
| **Circuit Breaker** | SMTP server down | 5 failures = halt for 30 sec |
| **Bulkhead** | Kafka consumer threads | Max 10 concurrent messages |

### Dependencies (package.json)
```json
{
  "dependencies": {
    "express": "^5.1.0",
    "mongoose": "^8.0.3",
    "kafkajs": "^2.2.4",
    "nodemailer": "^9.0.5",
    "axios": "^1.6.0"
  },
  "devDependencies": {
    "nodemon": "^3.1.4"
  }
}
```

---

# Part 4: Infrastructure & Middleware Services

## Eureka Server (:8761) — Service Registry

### Purpose
- Microservices auto-register themselves
- Service discovery (no hardcoded URLs)
- Health checks & load balancing

### Configuration (eureka-server/application.yml)
```yaml
server:
  port: 8761

eureka:
  instance:
    hostname: localhost
  client:
    registerWithEureka: false
    fetchRegistry: false
  server:
    enableSelfPreservation: false
    evictionIntervalTimerInMs: 5000

spring:
  application:
    name: eureka-server
```

### Client-Side Registration (in all microservices)
```yaml
# bootstrap.yml
eureka:
  client:
    serviceUrl:
      defaultZone: http://localhost:8761/eureka/
  instance:
    preferIpAddress: true
```

---

## Config Server (:8888) — Centralized Configuration

### Purpose
- Store configuration for all services
- Environment-specific configs (dev, staging, prod)
- Dynamic refresh without restart

### Structure
```
config-repo/ (Git repository)
├── auth-service.yml
├── auth-service-dev.yml
├── auth-service-prod.yml
├── employee-service.yml
├── workflow-service.yml
├── audit-service.yml
└── api-gateway.yml
```

### Example: auth-service.yml
```yaml
spring:
  kafka:
    bootstrap-servers: localhost:9092
  datasource:
    url: jdbc:mysql://localhost:3306/eop_core
    username: root
    password: ${DB_PASSWORD}

jwt:
  secret: ${JWT_SECRET:dev-secret-change-me}
  expiration-ms: 28800000

resilience4j:
  retry:
    instances:
      kafka-publish:
        maxAttempts: 3
        waitDuration: 1000
  
  circuitbreaker:
    instances:
      token-cache:
        slidingWindowSize: 100
        failureRateThreshold: 50
        waitDurationInOpenState: 5000
```

### Client-Side Bootstrap (in all microservices)
```yaml
# bootstrap.yml
spring:
  cloud:
    config:
      uri: http://localhost:8888
      profile: ${SPRING_PROFILE:dev}
      label: main
  application:
    name: auth-service
```

---

## Spring Cloud API Gateway (:9000) — Reverse Proxy & Auth

### Core Responsibilities
1. **Single Entry Point** — all client requests go through gateway
2. **Authentication** — validate JWT once, propagate identity
3. **Authorization** — enforce roles at gateway level
4. **Rate Limiting** — Bucket4J per user/endpoint
5. **Resilience** — timeout, retry, circuit breaker, bulkhead
6. **Dynamic Routing** — path-based, header-based, weight-based

### Architecture
```
Client Request
    ↓
Apache (:8000) — reverse proxy to Gateway
    ↓
API Gateway (:9000)
    ├─ 1. JwtAuthenticationFilter (verify JWT)
    ├─ 2. RateLimitFilter (Bucket4J)
    ├─ 3. GatewayRoutesConfig (route to microservices)
    ├─ 4. ResilienceConfig (apply patterns)
    └─ 5. Forward to target microservice
```

### Gateway Configuration (application.yml)
```yaml
server:
  port: 9000

spring:
  application:
    name: api-gateway
  cloud:
    gateway:
      routes:
        # Auth Service
        - id: auth-service
          uri: lb://auth-service
          predicates:
            - Path=/api/auth/**
          filters:
            - RewritePath=/api/auth/(?<segment>.*), /api/auth/$\{segment}
            - RateLimiter=#{T(java.util.UUID).randomUUID().toString()}
            - CircuitBreaker=authServiceCB
            - Retry=3

        # Employee Service
        - id: employee-service
          uri: lb://employee-service
          predicates:
            - Path=/api/employees/**
          filters:
            - RewritePath=/api/employees/(?<segment>.*), /api/employees/$\{segment}
            - RateLimiter=#{T(java.util.UUID).randomUUID().toString()}
            - CircuitBreaker=employeeServiceCB

        # Workflow Service
        - id: workflow-service
          uri: lb://workflow-service
          predicates:
            - Path=/api/tasks/**,/api/approvals/**,/api/access-requests/**
          filters:
            - RateLimiter=#{T(java.util.UUID).randomUUID().toString()}
            - CircuitBreaker=workflowServiceCB

        # Audit Service
        - id: audit-service
          uri: lb://audit-service
          predicates:
            - Path=/audit-api/**
          filters:
            - RewritePath=/audit-api/(?<segment>.*), /api/$\{segment}
            - RateLimiter=#{T(java.util.UUID).randomUUID().toString()}

      # Global filters
      globalcors:
        cors-configurations:
          '[/**]':
            allowedOrigins: "http://localhost:8000"
            allowedMethods: GET,POST,PUT,DELETE,OPTIONS
            allowedHeaders: "*"
            credentials: true

eureka:
  client:
    serviceUrl:
      defaultZone: http://localhost:8761/eureka/

management:
  endpoints:
    web:
      exposure:
        include: actuator,gateway,health
```

### 4.1: JWT Authentication at Gateway Level

#### JwtAuthenticationFilter
```java
@Component
public class JwtAuthenticationFilter extends AbstractGatewayFilterFactory<JwtAuthenticationFilter.Config> {

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            
            try {
                // 1. Extract JWT from Authorization header
                String authHeader = request.getHeaders().getFirst("Authorization");
                if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                    throw new AuthException("Missing or invalid Authorization header");
                }
                
                String token = authHeader.substring(7);
                
                // 2. Validate JWT
                Claims claims = tokenProvider.validateAndGetClaims(token);
                
                // 3. Extract identity
                Long userId = claims.get("userId", Long.class);
                String role = claims.get("role", String.class);
                String email = claims.getSubject();
                
                // 4. Add identity to request headers (propagate downstream)
                ServerHttpRequest mutatedRequest = request.mutate()
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", role)
                    .header("X-User-Email", email)
                    .header("X-User-Authenticated", "true")
                    .build();
                
                // 5. Continue to next filter
                return chain.filter(exchange.mutate().request(mutatedRequest).build());
                
            } catch (JwtException | AuthException ex) {
                // Invalid token → return 401
                return handleAuthError(exchange, ex);
            }
        };
    }

    private Mono<Void> handleAuthError(ServerWebExchange exchange, Exception ex) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        
        String errorJson = "{\"error\": \"Unauthorized: " + ex.getMessage() + "\"}";
        DataBuffer dataBuffer = response.bufferFactory().wrap(errorJson.getBytes());
        
        return response.writeWith(Mono.just(dataBuffer));
    }

    public static class Config {}
}
```

#### How Downstream Services Receive Identity

After gateway authentication, each microservice:

```java
// In any controller
@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    @GetMapping("/{id}")
    public ResponseEntity<EmployeeDTO> getEmployee(
        @PathVariable Long id,
        @RequestHeader("X-User-Id") Long userId,
        @RequestHeader("X-User-Role") String role,
        @RequestHeader("X-User-Email") String email
    ) {
        // User identity is ALREADY verified by gateway
        // No need to validate JWT again
        
        // Authorization check (optional, at service level)
        if ("NEW_HIRE".equals(role) && !id.equals(userId)) {
            throw new AccessDeniedException("New hires can only view their own profile");
        }
        
        return ResponseEntity.ok(employeeService.getEmployee(id));
    }
}
```

#### Identity Propagation Flow

```
1. Client sends request with JWT:
   GET /api/employees/123
   Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...

2. Gateway JwtAuthenticationFilter:
   ✓ Validates JWT
   ✓ Extracts userId=42, role=MANAGER, email=john@example.com
   ✓ Adds headers to request:
     X-User-Id: 42
     X-User-Role: MANAGER
     X-User-Email: john@example.com
     X-User-Authenticated: true

3. Gateway routes to Employee Service (via Eureka):
   GET http://employee-service:8082/api/employees/123
   + Headers: X-User-Id, X-User-Role, X-User-Email

4. Employee Service controller receives headers:
   ✓ User identity is ALREADY trusted (gateway verified it)
   ✓ No JWT validation needed
   ✓ Only authorization checks needed (can this user access employee 123?)

5. Response sent back through gateway to client:
   HTTP 200 + employee data
```

#### Benefits
- ✅ JWT validation happens ONCE at gateway (not in each service)
- ✅ No shared JWT_SECRET across services (only gateway knows it)
- ✅ Services trust headers from gateway (via network isolation)
- ✅ Central authorization enforcement possible
- ✅ Easy to audit authentication at gateway level

---

### 4.2: Dynamic Routing

#### Path-Based Routing
```yaml
spring:
  cloud:
    gateway:
      routes:
        # Route all /api/employees/* to employee-service
        - id: employee-routes
          uri: lb://employee-service
          predicates:
            - Path=/api/employees/**
```

#### Header-Based Routing (A/B Testing)
```yaml
routes:
  - id: employee-service-v1
    uri: lb://employee-service-v1:0.9    # 90% traffic
    predicates:
      - Path=/api/employees/**
      - Header=X-Version, v1

  - id: employee-service-v2
    uri: lb://employee-service-v2:0.1    # 10% canary
    predicates:
      - Path=/api/employees/**
      - Header=X-Version, v2
```

#### Traffic Weight-Based Routing (Canary Deployment)
```java
@Component
public class TrafficWeightRoutingConfig {
    
    @Bean
    public RouteLocator customRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
            // 95% → stable version
            .route("employee-stable", r -> r
                .path("/api/employees/**")
                .and()
                .weight("employee-group", 95)  // 95% of traffic
                .uri("lb://employee-service-stable"))
            
            // 5% → canary version
            .route("employee-canary", r -> r
                .path("/api/employees/**")
                .and()
                .weight("employee-group", 5)   // 5% canary
                .uri("lb://employee-service-canary"))
            
            .build();
    }
}
```

#### Method-Based Routing
```yaml
routes:
  - id: read-operations
    uri: lb://employee-service-read
    predicates:
      - Path=/api/employees/**
      - Method=GET

  - id: write-operations
    uri: lb://employee-service-write
    predicates:
      - Path=/api/employees/**
      - Method=POST,PUT,DELETE
```

---

### 4.3: Rate Limiting with Bucket4J

#### Bucket4J Rate Limiting Filter
```java
@Component
public class RateLimiterFilter extends AbstractGatewayFilterFactory<RateLimiterFilter.Config> {

    private final Bucket4jConfig bucket4jConfig;

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            String userId = exchange.getRequest().getHeaders().getFirst("X-User-Id");
            String endpoint = exchange.getRequest().getPath().toString();
            
            // Per-user-per-endpoint rate limit
            String key = userId + ":" + endpoint;
            
            if (!bucket4jConfig.allowRequest(key)) {
                ServerHttpResponse response = exchange.getResponse();
                response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                response.getHeaders().add("X-Rate-Limit-Retry-After-Seconds", "60");
                return response.setComplete();
            }
            
            return chain.filter(exchange);
        };
    }

    public static class Config {}
}
```

#### Bucket4J Configuration
```java
@Configuration
public class Bucket4jConfig {

    private final Map<String, Bucket> cache = new ConcurrentHashMap<>();

    public boolean allowRequest(String key) {
        Bucket bucket = cache.computeIfAbsent(key, k -> createBucket());
        return bucket.tryConsume(1);
    }

    private Bucket createBucket() {
        Bandwidth limit = Bandwidth.classic(100, Refill.intervally(100, Duration.ofMinutes(1)));
        return Bucket4j.builder()
            .addLimit(limit)
            .build();
    }
}
```

#### Rate Limit Rules
```yaml
eop:
  ratelimit:
    # Global limit
    default: 1000 requests per hour
    
    # Per-endpoint limits
    endpoints:
      /api/auth/login: 10 requests per minute (prevent brute force)
      /api/employees: 100 requests per hour
      /api/tasks: 100 requests per hour
      /api/approvals: 100 requests per hour
      /audit-api: 50 requests per hour
    
    # Per-role limits
    roles:
      NEW_HIRE: 100 requests per hour
      MANAGER: 500 requests per hour
      IT: 500 requests per hour
      HR_ADMIN: 1000 requests per hour
```

---

## Apache HTTP Server (:8000) — Frontend Serving & Reverse Proxy

### Purpose
- Serve static React build (replaces Vite in production)
- Reverse proxy to API Gateway
- SPA routing fallback

### Installation & Configuration

#### Install Apache
```powershell
winget install --id ApacheLounge.httpd --accept-package-agreements
```

#### Configuration (C:\Apache24\conf\httpd.conf)

Replace `DocumentRoot` section:
```apache
Listen 8000
ServerName localhost:8000

# Enable required modules
LoadModule rewrite_module modules/mod_rewrite.so
LoadModule proxy_module modules/mod_proxy.so
LoadModule proxy_http_module modules/mod_proxy_http.so
LoadModule headers_module modules/mod_headers.so

# Serve React static files
DocumentRoot "C:/path/to/eop-platform/client/dist"

<Directory "C:/path/to/eop-platform/client/dist">
    # Enable SPA routing — any 404 becomes index.html
    RewriteEngine On
    RewriteBase /
    RewriteCond %{REQUEST_FILENAME} !-f
    RewriteCond %{REQUEST_FILENAME} !-d
    RewriteRule ^(.*)$ /index.html [L]
    
    # Allow all requests
    Order allow,deny
    Allow from all
</Directory>

# Reverse proxy to API Gateway
ProxyPreserveHost On
ProxyRequests Off

# All /api/* requests → Gateway :9000
ProxyPass "/api/" "http://localhost:9000/api/"
ProxyPassReverse "/api/" "http://localhost:9000/api/"

# All /audit-api/* requests → Gateway :9000 (which routes to audit service)
ProxyPass "/audit-api/" "http://localhost:9000/audit-api/"
ProxyPassReverse "/audit-api/" "http://localhost:9000/audit-api/"

# Set headers
<Location "/">
    Header set Cache-Control "public, max-age=3600"
</Location>
<Location "/api/">
    Header unset Cache-Control
</Location>
```

#### Start Apache
```powershell
cd C:\Apache24
bin\httpd.exe -t              # Test config
bin\httpd.exe                 # Run in foreground
```

or as Windows service:
```powershell
bin\httpd.exe -k install -n "EOP-Apache"
net start EOP-Apache
```

---

# Part 5: Resilience Patterns Implementation

## Overview: 5 Resilience Patterns

| Pattern | Purpose | When to Use | Config |
|---------|---------|---|---|
| **Timeout** | Prevent hanging requests | Always on external calls | 2-10 sec |
| **Retry** | Handle transient failures | On network/DB timeouts | 3 attempts, backoff |
| **Fallback** | Provide default response | When service down | Cache/default value |
| **Circuit Breaker** | Fail fast, prevent cascade | Repeated failures | 5 failures = open |
| **Bulkhead** | Isolate workloads | Different operation types | 2-3 thread pools |

## Library: Resilience4J (Spring Boot 3.x)

### Dependency
```xml
<dependency>
    <groupId>io.github.resilience4j</groupId>
    <artifactId>resilience4j-spring-boot3</artifactId>
    <version>2.1.0</version>
</dependency>
<dependency>
    <groupId>io.github.resilience4j</groupId>
    <artifactId>resilience4j-kafka</artifactId>
    <version>2.1.0</version>
</dependency>
```

---

### Pattern 1: Timeout

#### Purpose
Stop waiting for a response after N seconds.

#### Use Cases
- Database queries (MySQL)
- Feign client calls to other microservices
- Kafka produce/consume operations
- External API calls

#### Configuration (application.yml)
```yaml
resilience4j:
  timelimiter:
    instances:
      db-query:
        timeoutDuration: 2s
        cancelRunningFuture: true
      
      feign-call:
        timeoutDuration: 5s
      
      kafka-produce:
        timeoutDuration: 10s
```

#### Implementation (Auth Service Example)
```java
@Service
@Slf4j
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @TimeLimiter(name = "db-query")
    public CompletableFuture<User> getUserByIdAsync(Long userId) {
        return CompletableFuture.supplyAsync(() -> {
            log.info("Fetching user {}", userId);
            return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User " + userId + " not found"));
        });
    }
}
```

#### Controller
```java
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UserService userService;

    @GetMapping("/current-user")
    public CompletableFuture<ResponseEntity<UserDTO>> getCurrentUser(
        @RequestHeader("X-User-Id") Long userId
    ) {
        return userService.getUserByIdAsync(userId)
            .thenApply(user -> ResponseEntity.ok(UserDTO.from(user)))
            .exceptionally(ex -> {
                log.error("Timeout or error fetching user", ex);
                return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).build();
            });
    }
}
```

---

### Pattern 2: Retry

#### Purpose
Attempt the operation multiple times if it fails.

#### Use Cases
- Network failures (transient)
- Kafka producer failures
- Calling microservices via Feign
- Database connection pool exhaustion

#### Configuration (application.yml)
```yaml
resilience4j:
  retry:
    instances:
      kafka-publish:
        maxAttempts: 3
        waitDuration: 1000                     # 1 second
        intervalFunction: exponential          # Exponential backoff
        exponentialRandomizationFactor: 0.5
      
      feign-employee-service:
        maxAttempts: 3
        waitDuration: 500
        retryExceptions:
          - org.springframework.web.client.ResourceAccessException
          - feign.FeignException
      
      db-query:
        maxAttempts: 2
        waitDuration: 200
```

#### Implementation (Kafka Producer — Workflow Service)
```java
@Component
@Slf4j
public class WorkflowEventProducer {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Retry(name = "kafka-publish", fallbackMethod = "kafkaPublishFallback")
    public void publishTaskCreated(Long taskId, String taskName, Long employeeId) {
        try {
            Map<String, Object> payload = Map.of(
                "type", "TASK_CREATED",
                "payload", Map.of(
                    "taskId", taskId,
                    "taskName", taskName,
                    "employeeId", employeeId,
                    "timestamp", Instant.now().toString()
                )
            );
            
            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send("eop-events", json);
            log.info("Published TASK_CREATED event for task {}", taskId);
            
        } catch (JsonProcessingException e) {
            log.error("Failed to publish event: {}", e.getMessage());
            throw new RuntimeException("Event publishing failed", e);
        }
    }

    // Fallback: log to file if all retries fail
    public void kafkaPublishFallback(Long taskId, String taskName, Long employeeId, Exception e) {
        log.error("All retries exhausted. Logging to file for manual processing. Task: {}", taskId, e);
        // Write to file for async processing
        FileUtil.writeToFailedEventsLog(Map.of(
            "taskId", taskId,
            "type", "TASK_CREATED",
            "timestamp", Instant.now().toString()
        ));
    }
}
```

#### Feign Client with Retry (Employee Service)
```java
@Configuration
public class FeignRetryConfig {
    
    @Bean
    public Retryer feignRetryer() {
        return new Retryer.Default(100, 1000, 3);  // 100ms initial, 1s max, 3 attempts
    }
}

@FeignClient(
    name = "auth-service",
    url = "${auth.service.url}",
    configuration = FeignRetryConfig.class
)
@Retry(name = "feign-auth-service")
public interface AuthServiceClient {
    
    @GetMapping("/api/auth/users/{userId}")
    User getUserById(@PathVariable Long userId);
}
```

---

### Pattern 3: Fallback

#### Purpose
Return a default response when the operation fails.

#### Use Cases
- Service temporarily unavailable
- Cached data as fallback
- Graceful degradation

#### Configuration (application.yml)
```yaml
resilience4j:
  fallback:
    instances:
      employee-list-fallback:
        enabled: true
      cache-enabled: true
```

#### Implementation (Employee Service)
```java
@Service
@Slf4j
public class EmployeeService {

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EmployeeCache employeeCache;  // Local cache

    @Timeout(name = "db-query")
    public List<EmployeeDTO> listEmployees(int page, int size) {
        return employeeRepository.findAll(PageRequest.of(page, size))
            .stream()
            .map(EmployeeDTO::from)
            .collect(Collectors.toList());
    }

    // Fallback: return cached employees
    public List<EmployeeDTO> listEmployeesFallback(int page, int size, Exception e) {
        log.warn("Database call failed, returning cached employees", e);
        return employeeCache.getEmployeeList()
            .stream()
            .skip((long) page * size)
            .limit(size)
            .map(EmployeeDTO::from)
            .collect(Collectors.toList());
    }
}
```

#### Controller with Fallback
```java
@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    @Autowired
    private EmployeeService employeeService;

    @GetMapping
    @Timeout(name = "db-query")
    public ResponseEntity<List<EmployeeDTO>> listEmployees(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        try {
            List<EmployeeDTO> employees = employeeService.listEmployees(page, size);
            return ResponseEntity.ok(employees);
        } catch (TimeoutException e) {
            log.warn("Timeout, returning cached data");
            return ResponseEntity.ok(employeeService.listEmployeesFallback(page, size, e));
        }
    }
}
```

---

### Pattern 4: Circuit Breaker

#### Purpose
Fail fast when a service is repeatedly failing (prevent cascading failures).

#### Use Cases
- Repeated failures to a downstream service
- Prevent wasting resources on doomed requests
- Give service time to recover

#### Configuration (application.yml)
```yaml
resilience4j:
  circuitbreaker:
    instances:
      auth-service-client:
        slidingWindowSize: 100
        failureRateThreshold: 50              # Open after 50% failures
        waitDurationInOpenState: 30000        # Try again after 30 sec
        recordExceptions:
          - org.springframework.web.client.RestClientException
      
      employee-service-client:
        slidingWindowSize: 50
        failureRateThreshold: 50
        waitDurationInOpenState: 60000        # Longer recovery time
      
      kafka-producer:
        slidingWindowSize: 100
        failureRateThreshold: 30
        waitDurationInOpenState: 10000
```

#### States
```
CLOSED (Normal)
  ↓ Failures exceed threshold
OPEN (Blocking all calls)
  ↓ After waitDuration
HALF_OPEN (Testing if service recovered)
  ↓ If success → CLOSED
  ↓ If failure → OPEN
```

#### Implementation (Feign Client with Circuit Breaker)
```java
@FeignClient(
    name = "auth-service",
    url = "${auth.service.url}",
    fallback = AuthServiceClientFallback.class
)
@CircuitBreaker(name = "auth-service-client")
public interface AuthServiceClient {
    
    @GetMapping("/api/auth/users/{userId}")
    User getUserById(@PathVariable Long userId);
}

@Component
@Slf4j
public class AuthServiceClientFallback implements AuthServiceClient {
    
    @Override
    public User getUserById(Long userId) {
        log.error("Auth service circuit breaker is OPEN. Returning fallback user.");
        return User.builder()
            .userId(userId)
            .email("unknown@example.com")
            .role(Role.NEW_HIRE)
            .build();
    }
}
```

#### Monitoring Circuit Breaker State
```java
@RestController
@RequestMapping("/internal/health")
@Slf4j
public class HealthController {
    
    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;
    
    @GetMapping("/circuit-breakers")
    public ResponseEntity<Map<String, String>> getCircuitBreakerStates() {
        Map<String, String> states = new HashMap<>();
        
        circuitBreakerRegistry.getAllCircuitBreakers().forEach(cb -> {
            states.put(cb.getName(), cb.getState().toString());
        });
        
        return ResponseEntity.ok(states);
    }
}
```

---

### Pattern 5: Bulkhead

#### Purpose
Isolate different workloads to prevent one from starving others.

#### Use Cases
- Separate thread pools for read vs. write operations
- Isolate slow batch operations from fast API calls
- Different SLAs for different operation types

#### Configuration (application.yml)
```yaml
resilience4j:
  bulkhead:
    instances:
      api-calls:
        maxConcurrentCalls: 100
        maxWaitDuration: 10ms
      
      batch-operations:
        maxConcurrentCalls: 10
        maxWaitDuration: 100ms
      
      kafka-consumer:
        maxConcurrentCalls: 10
        maxWaitDuration: 5s
```

#### Implementation (Employee Service)
```java
@Service
@Slf4j
public class EmployeeService {

    @Autowired
    private EmployeeRepository employeeRepository;

    // Fast API endpoint — high concurrency allowed
    @Bulkhead(name = "api-calls", type = Bulkhead.Type.THREADPOOL)
    public EmployeeDTO getEmployeeById(Long id) {
        return EmployeeDTO.from(employeeRepository.findById(id)
            .orElseThrow(() -> new EmployeeNotFoundException("Employee not found")));
    }

    // Slow bulk import — separate bulkhead, limited concurrency
    @Bulkhead(name = "batch-operations", type = Bulkhead.Type.THREADPOOL)
    public void bulkImportEmployees(List<EmployeeImportDTO> employees) {
        log.info("Starting bulk import of {} employees", employees.size());
        
        // Slow processing
        employees.forEach(emp -> {
            Employee entity = emp.toEntity();
            employeeRepository.save(entity);
            log.info("Imported employee: {}", emp.getFullName());
        });
        
        log.info("Bulk import completed");
    }
}
```

#### Controller
```java
@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    @Autowired
    private EmployeeService employeeService;

    // Fast endpoint
    @GetMapping("/{id}")
    public ResponseEntity<EmployeeDTO> getEmployee(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.getEmployeeById(id));
    }

    // Slow bulk import — separate bulkhead prevents blocking other requests
    @PostMapping("/bulk-import")
    public ResponseEntity<String> bulkImport(@RequestBody List<EmployeeImportDTO> employees) {
        try {
            employeeService.bulkImportEmployees(employees);
            return ResponseEntity.accepted().body("Import started");
        } catch (BulkheadFullException e) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body("Bulk import in progress. Please try again later.");
        }
    }
}
```

---

## Combined Example: Feign Client with ALL 5 Patterns

```java
@FeignClient(
    name = "employee-service",
    url = "${employee.service.url}",
    fallback = EmployeeServiceClientFallback.class
)
@CircuitBreaker(name = "employee-service")
@Retry(name = "employee-service")
@Timeout(name = "employee-service")
@Bulkhead(name = "feign-calls")
public interface EmployeeServiceClient {
    
    @GetMapping("/api/employees/{id}")
    CompletableFuture<Employee> getEmployeeById(@PathVariable Long id);
    
    @GetMapping("/api/employees")
    CompletableFuture<List<Employee>> listEmployees();
    
    @PostMapping("/api/employees/bulk-import")
    CompletableFuture<String> bulkImport(@RequestBody List<EmployeeImportDTO> employees);
}

// Fallback when all patterns fail
@Component
@Slf4j
public class EmployeeServiceClientFallback implements EmployeeServiceClient {
    
    @Override
    public CompletableFuture<Employee> getEmployeeById(Long id) {
        log.error("Employee service unavailable. Returning fallback.");
        return CompletableFuture.completedFuture(
            Employee.builder()
                .employeeId(id)
                .fullName("Unknown Employee")
                .status("UNKNOWN")
                .build()
        );
    }
    
    @Override
    public CompletableFuture<List<Employee>> listEmployees() {
        log.error("Employee service unavailable. Returning empty list.");
        return CompletableFuture.completedFuture(Collections.emptyList());
    }
    
    @Override
    public CompletableFuture<String> bulkImport(List<EmployeeImportDTO> employees) {
        log.error("Employee service unavailable. Queuing for retry.");
        // Queue to file for later processing
        return CompletableFuture.completedFuture("Import queued for later processing");
    }
}
```

---

# Part 6: Database Strategy

## Question: Shared DB vs. Separate DBs?

### Recommendation: **Shared MySQL Database**

**Rationale:**
1. **Foreign key integrity** — Employee ↔ User, Task ↔ Employee relationships
2. **Transactions** — Onboarding workflow must be atomic
3. **This scale** — 3 microservices, single domain, not big enough for separate DBs
4. **Simplicity** — No distributed transactions, eventual consistency complexity

### Database Schema (Shared eop_core)

```sql
-- Auth Service owns
CREATE TABLE users (
    user_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    must_change_password BOOLEAN DEFAULT FALSE,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_role CHECK (role IN ('HR_ADMIN', 'MANAGER', 'IT', 'NEW_HIRE'))
);

-- Employee Service owns
CREATE TABLE employees (
    employee_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    full_name VARCHAR(255) NOT NULL,
    department VARCHAR(255) NOT NULL,
    manager_user_id BIGINT NOT NULL,
    status VARCHAR(20) DEFAULT 'NOT_STARTED',
    profile_completion_pct INT DEFAULT 0,
    phone VARCHAR(255),
    address VARCHAR(255),
    emergency_contact_name VARCHAR(255),
    emergency_contact_phone VARCHAR(255),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(user_id),
    FOREIGN KEY (manager_user_id) REFERENCES users(user_id),
    CONSTRAINT chk_status CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED'))
);

-- Workflow Service owns
CREATE TABLE tasks (
    task_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    task_name VARCHAR(255) NOT NULL,
    owner_role VARCHAR(20) NOT NULL,
    status VARCHAR(20) DEFAULT 'PENDING',
    due_date DATE,
    completed_date DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (employee_id) REFERENCES employees(employee_id)
);

CREATE TABLE approval_items (
    approval_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    manager_user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    status VARCHAR(20) DEFAULT 'PENDING',
    comment VARCHAR(255),
    decided_date DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (employee_id) REFERENCES employees(employee_id),
    FOREIGN KEY (manager_user_id) REFERENCES users(user_id)
);

CREATE TABLE access_requests (
    access_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    item_name VARCHAR(255) NOT NULL,
    status VARCHAR(20) DEFAULT 'PENDING',
    granted_by_user_id BIGINT,
    granted_date DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (employee_id) REFERENCES employees(employee_id),
    FOREIGN KEY (granted_by_user_id) REFERENCES users(user_id)
);

-- Indices for performance
CREATE INDEX idx_employees_manager ON employees(manager_user_id);
CREATE INDEX idx_tasks_employee_status ON tasks(employee_id, status);
CREATE INDEX idx_approvals_manager_status ON approval_items(manager_user_id, status);
CREATE INDEX idx_access_status ON access_requests(status);
```

### Data Access Pattern

**Each service accesses ONLY its tables:**

```java
// Auth Service — can query users table only
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
}

// Employee Service — can query employees table
// Can read from users (for reference) but never writes
@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    List<Employee> findByManagerUserId(Long managerId);
}

// Workflow Service — can query tasks, approvals, access_requests
// Can read employees & users for reference
@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByEmployeeIdAndStatus(Long employeeId, String status);
}
```

### Advantages of Shared DB
✅ Foreign key constraints (data integrity)
✅ ACID transactions (atomic onboarding)
✅ No eventual consistency issues
✅ Simpler than distributed transactions
✅ Easy to query across services if needed
✅ Single DB to manage/backup

### Disadvantages
❌ Can't scale databases independently
❌ Schema changes affect all services
❌ (Not relevant here) Tight coupling via shared schema

### Migration Path (if needed in future)

When you scale to 5+ services or need independent scaling:
1. Each service gets its own database
2. Kafka becomes the primary communication (event streaming)
3. Services query each other via REST/gRPC (not direct DB access)
4. Foreign key integrity → moved to application level
5. Distributed transactions → Saga pattern (as in FTGO reference)

**For now: Shared MySQL is correct.**

---

# Part 7: Implementation Roadmap

## Phase 1: Setup Infrastructure (Week 1)

### 1.1 Create Directory Structure
```bash
# Create all service directories
mkdir -p eureka-server/src/main/java/com/eop/discovery
mkdir -p config-server/src/main/java/com/eop/config
mkdir -p config-server/config-repo
mkdir -p api-gateway/src/main/java/com/eop/gateway
mkdir -p auth-service/src/main/java/com/eop/auth
mkdir -p employee-service/src/main/java/com/eop/employee
mkdir -p workflow-service/src/main/java/com/eop/workflow
mkdir -p audit-service/src
```

### 1.2 Eureka Server
- [ ] Create pom.xml (from reference FTGO config-server)
- [ ] Create `EurekaServerApplication.java`
- [ ] Configure `application.yml` for standalone mode
- [ ] Test at `http://localhost:8761`

### 1.3 Config Server
- [ ] Create pom.xml
- [ ] Create `ConfigServerApplication.java`
- [ ] Set up Git repo for configs (config-repo/)
- [ ] Create config files for each service
- [ ] Test config server at `http://localhost:8888`

### 1.4 API Gateway
- [ ] Create pom.xml with Spring Cloud Gateway
- [ ] Create `GatewayApplication.java`
- [ ] Create `JwtAuthenticationFilter.java`
- [ ] Create `GatewayRoutesConfig.java` (routing rules)
- [ ] Test at `http://localhost:9000`

## Phase 2: Split Java Monolith (Week 2-3)

### 2.1 Auth Service
- [ ] Copy pom.xml template
- [ ] Move `User`, `UserRepository`, `JwtTokenProvider` from monolith
- [ ] Create `AuthController.java` with endpoints
- [ ] Create `AuthEventProducer.java` for Kafka
- [ ] Add Resilience4J patterns (timeout, retry, circuit breaker)
- [ ] Bootstrap with config server
- [ ] Register with Eureka
- [ ] Test all 3 endpoints

### 2.2 Employee Service
- [ ] Copy pom.xml template
- [ ] Move `Employee`, `EmployeeRepository`, `EmployeeService` from monolith
- [ ] Create `EmployeeController.java` with endpoints
- [ ] Create `EmployeeEventProducer.java`
- [ ] Create `EmployeeEventConsumer.java` (listen for USER_CREATED)
- [ ] Create `AuthServiceClient.java` (Feign with fallback)
- [ ] Add Resilience4J patterns
- [ ] Bootstrap with config server
- [ ] Register with Eureka
- [ ] Test all 3 endpoints

### 2.3 Workflow Service
- [ ] Copy pom.xml template
- [ ] Move `Task`, `ApprovalItem`, `AccessRequest` entities
- [ ] Create controllers + services
- [ ] Create `WorkflowEventProducer.java` & `WorkflowEventConsumer.java`
- [ ] Create Feign clients for Auth & Employee services
- [ ] Add Resilience4J patterns
- [ ] Bootstrap with config server
- [ ] Register with Eureka

## Phase 3: Kafka Communication (Week 3-4)

### 3.1 Update Kafka Topics
```bash
# Create events topic with proper partitions
bin/windows/kafka-topics.bat --create \
  --topic eop-events \
  --bootstrap-server localhost:9092 \
  --partitions 3 \
  --replication-factor 1 \
  --config retention.ms=604800000
```

### 3.2 Update Node Audit Service
- [ ] Create `EurekaClient.js` registration
- [ ] Update Kafka consumer (already exists)
- [ ] Add retry logic for email failures
- [ ] Add Slack integration for critical alerts
- [ ] Test event consumption

## Phase 4: Frontend & Reverse Proxy (Week 4)

### 4.1 React Frontend Updates
- [ ] Update `.env.production` to use Apache :8000
- [ ] Update `.env.development` to use Gateway :9000
- [ ] Build: `npm run build`

### 4.2 Apache Configuration
- [ ] Install Apache via winget
- [ ] Configure httpd.conf (as per section 4 above)
- [ ] Test SPA routing
- [ ] Test reverse proxy to gateway

## Phase 5: Testing & Documentation (Week 5)

### 5.1 Integration Testing
- [ ] Test all 4 services together
- [ ] Test Kafka event flow
- [ ] Test resilience patterns
- [ ] Test rate limiting
- [ ] Load testing

### 5.2 Documentation
- [ ] API documentation (Swagger at each service)
- [ ] Deployment guide
- [ ] Troubleshooting guide

---

# Part 8: Deployment Commands

## Local Development (All Services)

### Terminal 1: Eureka Server
```bash
cd eureka-server
mvn spring-boot:run
```

### Terminal 2: Config Server
```bash
cd config-server
mvn spring-boot:run
```

### Terminal 3: API Gateway
```bash
cd api-gateway
mvn spring-boot:run
```

### Terminal 4: Auth Service
```bash
cd auth-service
export SPRING_PROFILES_ACTIVE=dev
export JWT_SECRET=my-shared-secret-32-chars-min-ok
mvn spring-boot:run
```

### Terminal 5: Employee Service
```bash
cd employee-service
export SPRING_PROFILES_ACTIVE=dev
mvn spring-boot:run
```

### Terminal 6: Workflow Service
```bash
cd workflow-service
export SPRING_PROFILES_ACTIVE=dev
mvn spring-boot:run
```

### Terminal 7: MySQL
```bash
# Ensure MySQL is running
Get-Service MySQL | Start-Service
```

### Terminal 8: MongoDB
```bash
# Ensure MongoDB is running
Get-Service MongoDB | Start-Service
```

### Terminal 9: Kafka
```bash
cd C:\kafka\kafka_2.13-4.3.1
bin\windows\kafka-server-start.bat config\server.properties
```

### Terminal 10: Audit Service (Node)
```bash
cd audit-service
npm run dev
```

### Terminal 11: Apache
```bash
cd client
npm run build
cd C:\Apache24
bin\httpd.exe
```

### Access
- Frontend: `http://localhost:8000`
- API Gateway: `http://localhost:9000`
- Eureka Dashboard: `http://localhost:8761`
- Config Server: `http://localhost:8888`

---

# Part 9: Monitoring & Health Checks

## Health Check URLs

```bash
# Eureka
curl http://localhost:8761

# Config Server
curl http://localhost:8888/master/auth-service.yml

# API Gateway
curl http://localhost:9000/actuator/health

# Auth Service
curl http://localhost:8081/actuator/health

# Employee Service
curl http://localhost:8082/actuator/health

# Workflow Service
curl http://localhost:8083/actuator/health

# Audit Service
curl http://localhost:5001/health

# Circuit Breaker Status
curl http://localhost:9000/actuator/circuitbreakers
```

---

# Appendix A: pom.xml Parent POM Template

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.3.4</version>
        <relativePath/>
    </parent>

    <groupId>com.eop</groupId>
    <artifactId>auth-service</artifactId>
    <version>1.0-SNAPSHOT</version>
    <name>auth-service</name>
    <description>EOP — Auth Service</description>

    <properties>
        <java.version>17</java.version>
        <spring-cloud.version>2023.0.4</spring-cloud.version>
        <jjwt.version>0.12.6</jjwt.version>
        <resilience4j.version>2.1.0</resilience4j.version>
    </properties>

    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.springframework.cloud</groupId>
                <artifactId>spring-cloud-dependencies</artifactId>
                <version>${spring-cloud.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <dependencies>
        <!-- Spring Boot Web -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>

        <!-- Spring Cloud & Service Discovery -->
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-config</artifactId>
        </dependency>

        <!-- Data & ORM -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa</artifactId>
        </dependency>
        <dependency>
            <groupId>com.mysql</groupId>
            <artifactId>mysql-connector-j</artifactId>
            <scope>runtime</scope>
        </dependency>

        <!-- Security & JWT -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security</artifactId>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-api</artifactId>
            <version>${jjwt.version}</version>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-impl</artifactId>
            <version>${jjwt.version}</version>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-jackson</artifactId>
            <version>${jjwt.version}</version>
            <scope>runtime</scope>
        </dependency>

        <!-- Kafka -->
        <dependency>
            <groupId>org.springframework.kafka</groupId>
            <artifactId>spring-kafka</artifactId>
        </dependency>

        <!-- Resilience4J -->
        <dependency>
            <groupId>io.github.resilience4j</groupId>
            <artifactId>resilience4j-spring-boot3</artifactId>
            <version>${resilience4j.version}</version>
        </dependency>
        <dependency>
            <groupId>io.github.resilience4j</groupId>
            <artifactId>resilience4j-kafka</artifactId>
            <version>${resilience4j.version}</version>
        </dependency>
        <dependency>
            <groupId>io.github.resilience4j</groupId>
            <artifactId>resilience4j-feign</artifactId>
            <version>${resilience4j.version}</version>
        </dependency>

        <!-- Feign Client -->
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-openfeign</artifactId>
        </dependency>

        <!-- API Docs -->
        <dependency>
            <groupId>org.springdoc</groupId>
            <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
            <version>2.6.0</version>
        </dependency>

        <!-- Actuator & Monitoring -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator</artifactId>
        </dependency>

        <!-- Utilities -->
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
            <optional>true</optional>
        </dependency>

        <!-- Testing -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.security</groupId>
            <artifactId>spring-security-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

---

# Appendix B: Common Configuration Files

## bootstrap.yml (all microservices)

```yaml
spring:
  application:
    name: auth-service  # Change per service
  cloud:
    config:
      uri: http://localhost:8888
      profile: ${SPRING_PROFILE:dev}
      label: main
    discovery:
      client:
        simple:
          instances:
            config-server:
              - uri: http://localhost:8888
            eureka-server:
              - uri: http://localhost:8761

eureka:
  client:
    serviceUrl:
      defaultZone: http://localhost:8761/eureka/
  instance:
    prefer-ip-address: true
    health-check-url: http://${spring.cloud.client.hostname}:${server.port}/actuator/health
```

## application.yml (Auth Service example)

```yaml
server:
  port: 8081

spring:
  application:
    name: auth-service
  datasource:
    url: jdbc:mysql://localhost:3306/eop_core
    username: ${MYSQL_USER:root}
    password: ${MYSQL_PASSWORD:}
  jpa:
    hibernate:
      ddl-auto: validate
    show-sql: false
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP:localhost:9092}
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.apache.kafka.common.serialization.StringSerializer

jwt:
  secret: ${JWT_SECRET:dev-only-secret-change-me}
  expiration-ms: 28800000

resilience4j:
  timelimiter:
    instances:
      db-query:
        timeoutDuration: 2s
      kafka-publish:
        timeoutDuration: 10s
  
  retry:
    instances:
      kafka-publish:
        maxAttempts: 3
        waitDuration: 1000
        intervalFunction: exponential
  
  circuitbreaker:
    instances:
      token-cache:
        slidingWindowSize: 100
        failureRateThreshold: 50
        waitDurationInOpenState: 5000
  
  bulkhead:
    instances:
      api-calls:
        maxConcurrentCalls: 100
        maxWaitDuration: 10ms

management:
  endpoints:
    web:
      exposure:
        include: actuator,health,metrics,circuitbreakers
  endpoint:
    health:
      show-details: always
```

---

# Conclusion

This microservices upgrade transforms your Employee Onboarding Platform from a simple 2-service demo into an **enterprise-grade, scalable, resilient system** suitable for learning and showcasing microservices architecture.

**Key achievements:**
✅ 4 independent microservices (Auth, Employee, Workflow, Audit)
✅ Spring Cloud infrastructure (Eureka, Config Server, API Gateway)
✅ Centralized authentication & authorization at gateway
✅ 5 resilience patterns (timeout, retry, fallback, circuit breaker, bulkhead)
✅ Dynamic routing based on headers/methods/paths/traffic weight
✅ API rate limiting with Bucket4J
✅ Kafka-based event streaming
✅ Apache HTTP Server for production-like deployment

**This is production-grade architecture for a learning project.** Good luck! 🚀

---

# Implementation Notes / Deviations (added after implementation)

This document was the *design target*. The actual implementation followed it
closely but deliberately deviated in the following places — recorded here so
the doc and the codebase don't silently drift apart. The authoritative
cross-service contract used during implementation (ports, header names, Feign
shapes, Kafka event shapes, exact route table) lived in a build-time
`CONTRACTS.md`; the durable version of that information now lives in
[`SERVICE_ARCHITECTURE.md`](SERVICE_ARCHITECTURE.md) §2 and
[`DB_ARCHITECTURE.md`](DB_ARCHITECTURE.md) §1.1.

1. **Config Server backend**: native/classpath (`config-repo/` shipped inside
   `config-server`'s own JAR), not a separate Git repository as Part 2/4
   describe. Same effect (centralized, per-service YAML, environment
   overrides) with zero extra infrastructure for a local/dev-scale project.
   Every service also keeps its own local `application.yml` as a fallback via
   `spring.config.import: "optional:configserver:..."` (modern Spring Boot 3
   style) — no legacy `bootstrap.yml` anywhere in the codebase.

2. **Cross-service data access**: `employee-service` and `workflow-service`
   replaced the `@ManyToOne`/`@OneToOne` JPA relationships to other services'
   entities (e.g. `Employee.managerUser`, `OnboardingTask.employee`) with
   plain `Long` FK columns (`managerUserId`, `employeeId`, etc.), resolving
   the actual data via Feign calls when needed. The doc's Part 6 shared-MySQL
   recommendation was kept (still one `eop_core` schema, still real FK
   constraints at the DB level) — only the *application-layer* mapping
   changed, which is what makes the service boundaries real instead of
   cosmetic.

3. **Identity propagation hardening**: added a shared `X-Gateway-Secret`
   header (config property `gateway.internal-secret`) that every downstream
   service checks alongside the `X-User-*` headers from Part 4.1. The doc's
   design already trusted gateway-injected headers; this addition stops a
   client that bypasses the gateway (e.g. hitting `employee-service:8082`
   directly) from forging identity headers itself. Not a new user-facing
   feature — pure service-to-service hardening.

4. **`resilience4j-kafka` doesn't exist** as a published Maven artifact at any
   version (verified against Maven Central) — Part 3's Auth Service dependency
   list and Appendix A both reference it. Omitted everywhere; Kafka publishing
   stays a synchronous try/catch-wrapped call (matches the pre-existing
   `NodeIntegrationService` pattern), which needs no additional resilience4j
   module.

5. **Employee status/completion-% sync**: a new internal Kafka topic,
   `employee-completion-events`, was added (not in the original doc) so
   `workflow-service` can push freshly computed task/approval/access
   completion percentages to `employee-service` after every status change,
   which recomputes cached columns + `status` locally. Necessary because the
   original monolith's `EmployeeService.recomputeStatus` joined across what
   are now 2 separate services' tables — see
   [`DB_ARCHITECTURE.md`](DB_ARCHITECTURE.md) §1.1 for the full rationale and
   schema.

6. **Scope exclusions** (explicit product decisions, not oversights):
   - **Workflow Service** (Part 3, Service 3) implements ONLY its "Current
     Features" list. None of that section's "NEW Features (Minimum)" — task
     assignment to specific users, approval escalation, access-request
     categorization, SLA tracking, batch task creation — were implemented.
   - **Audit/Notification Service** (Part 3, Service 4) does NOT implement:
     retry-with-exponential-backoff email redelivery, Slack integration,
     email template customization, or multi-channel/SMS placeholders. Its
     existing notification-history/delivery-status tracking (`Notification.status`)
     was already present pre-upgrade and is considered satisfied as-is.

7. **`server-java` deleted, `server-node` renamed to `audit-service`** — both
   confirmed decisions (not silent, the alternative of leaving `server-java`
   archived-but-unused was considered and rejected to avoid stale duplicate
   code sitting alongside the services that now own its functionality).

8. **New "session management" feature (Auth Service)** backed by a new MySQL
   `sessions` table (hashed refresh tokens, revocation, expiry) rather than an
   in-memory map — survives restarts and matches the doc's own "shared MySQL"
   recommendation for state that needs to persist. See
   [`DB_ARCHITECTURE.md`](DB_ARCHITECTURE.md) §1.1 for the schema.

9. **Dashboard aggregation** (`workflow-service`'s HR/IT/Manager summaries,
   which need "all employees" / "employees managed by X") calls
   `employee-service`'s existing public `GET /api/employees` /
   `GET /api/employees/managed` endpoints directly (forwarding the original
   caller's own identity headers) rather than adding a new internal
   list-endpoint contract — the smallest change that keeps this pre-existing
   feature working unchanged across the split.

10. **No shared parent Maven POM.** Each of the 6 new Java modules
    (`eureka-server`, `config-server`, `api-gateway`, `auth-service`,
    `employee-service`, `workflow-service`) declares
    `spring-boot-starter-parent` directly and builds standalone, matching the
    pre-split `server-java`'s own convention (which had no aggregator either)
    — not what a from-scratch multi-module project would typically do, but
    consistent with what already existed in this repo.
