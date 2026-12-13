-- Employee Onboarding Platform - MySQL schema (eop_core)
-- Matches docs/DB_ARCHITECTURE.md. The Java service runs with
-- spring.jpa.hibernate.ddl-auto=update, so it will create/extend these tables
-- automatically on first run against an empty database - this file exists so
-- the schema can be reviewed/run manually (e.g. in DBeaver) independent of the app.

CREATE DATABASE IF NOT EXISTS eop_core;
USE eop_core;

CREATE TABLE IF NOT EXISTS users (
    user_id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    email          VARCHAR(255) NOT NULL UNIQUE,
    password_hash  VARCHAR(255) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_users_role CHECK (role IN ('HR_ADMIN', 'NEW_HIRE', 'MANAGER', 'IT'))
);

CREATE TABLE IF NOT EXISTS employees (
    employee_id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id                  BIGINT       NOT NULL UNIQUE,
    full_name                VARCHAR(255) NOT NULL,
    department                VARCHAR(255) NOT NULL,
    manager_user_id           BIGINT       NOT NULL,
    status                    VARCHAR(20)  NOT NULL DEFAULT 'NOT_STARTED',
    profile_completion_pct    INT          NOT NULL DEFAULT 0,
    -- Microservices split (see docs/MICROSERVICES_UPGRADE_PLAN.md "Implementation Notes"):
    -- task/approval/access completion now live in workflow-service's tables, so
    -- employee-service caches the last-computed percentages here instead of joining
    -- across services on every read. Kept in sync via the employee-completion-events
    -- Kafka topic, published by workflow-service after every task/approval/access change.
    task_completion_pct       INT          NOT NULL DEFAULT 100,
    approval_completion_pct   INT          NOT NULL DEFAULT 100,
    access_completion_pct     INT          NOT NULL DEFAULT 100,
    phone                      VARCHAR(255),
    address                    VARCHAR(255),
    emergency_contact_name     VARCHAR(255),
    emergency_contact_phone    VARCHAR(255),
    created_at                 DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_employees_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_employees_manager FOREIGN KEY (manager_user_id) REFERENCES users (user_id),
    CONSTRAINT chk_employees_status CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT chk_employees_profile_pct CHECK (profile_completion_pct BETWEEN 0 AND 100),
    CONSTRAINT chk_employees_task_pct CHECK (task_completion_pct BETWEEN 0 AND 100),
    CONSTRAINT chk_employees_approval_pct CHECK (approval_completion_pct BETWEEN 0 AND 100),
    CONSTRAINT chk_employees_access_pct CHECK (access_completion_pct BETWEEN 0 AND 100)
);

CREATE TABLE IF NOT EXISTS tasks (
    task_id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id     BIGINT       NOT NULL,
    task_name       VARCHAR(255) NOT NULL,
    owner_role      VARCHAR(20)  NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    due_date        DATE,
    completed_date  DATETIME,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tasks_employee FOREIGN KEY (employee_id) REFERENCES employees (employee_id),
    CONSTRAINT chk_tasks_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT chk_tasks_owner_role CHECK (owner_role IN ('HR_ADMIN', 'NEW_HIRE', 'MANAGER', 'IT'))
);

CREATE TABLE IF NOT EXISTS approval_items (
    approval_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id      BIGINT       NOT NULL,
    manager_user_id  BIGINT       NOT NULL,
    title            VARCHAR(255) NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    comment          VARCHAR(255),
    decided_date     DATETIME,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_approvals_employee FOREIGN KEY (employee_id) REFERENCES employees (employee_id),
    CONSTRAINT fk_approvals_manager FOREIGN KEY (manager_user_id) REFERENCES users (user_id),
    CONSTRAINT chk_approvals_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE TABLE IF NOT EXISTS access_requests (
    access_id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id          BIGINT       NOT NULL,
    item_name            VARCHAR(255) NOT NULL,
    status                VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    granted_by_user_id    BIGINT,
    granted_date          DATETIME,
    created_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_access_employee FOREIGN KEY (employee_id) REFERENCES employees (employee_id),
    CONSTRAINT fk_access_granted_by FOREIGN KEY (granted_by_user_id) REFERENCES users (user_id),
    CONSTRAINT chk_access_status CHECK (status IN ('PENDING', 'GRANTED'))
);

CREATE INDEX idx_employees_manager ON employees (manager_user_id);
CREATE INDEX idx_tasks_employee_status ON tasks (employee_id, status);
CREATE INDEX idx_approvals_manager_status ON approval_items (manager_user_id, status);
CREATE INDEX idx_access_status ON access_requests (status);

-- Microservices split: auth-service's session/refresh-token store (new "session
-- management" feature - see docs/MICROSERVICES_UPGRADE_PLAN.md Service 1). Owned
-- exclusively by auth-service; no other service reads or writes this table.
CREATE TABLE IF NOT EXISTS sessions (
    session_id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id             BIGINT       NOT NULL,
    refresh_token_hash  VARCHAR(255) NOT NULL UNIQUE,
    issued_at           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at          DATETIME     NOT NULL,
    revoked             BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_sessions_user FOREIGN KEY (user_id) REFERENCES users (user_id)
);

CREATE INDEX idx_sessions_user ON sessions (user_id);
