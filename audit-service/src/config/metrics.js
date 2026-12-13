const { metrics } = require('@opentelemetry/api');

const meter = metrics.getMeter(process.env.OTEL_SERVICE_NAME || 'audit-service');

const notificationsProcessed = meter.createCounter('eop_notifications_processed_total', {
    description: 'Credential, reminder, and password-reset notifications processed by audit-service',
});

const auditLogsCreated = meter.createCounter('eop_audit_logs_created_total', {
    description: 'Audit log records created by audit-service',
});

const httpRequests = meter.createCounter('eop_http_requests_total', {
    description: 'HTTP requests handled by audit-service',
});

const httpDuration = meter.createHistogram('eop_http_request_duration_seconds', {
    description: 'HTTP request duration for audit-service',
    unit: 's',
});

function recordNotification(type, status) {
    notificationsProcessed.add(1, { type, status });
}

function recordAuditLog(action) {
    auditLogsCreated.add(1, { action });
}

function recordHttpRequest(method, route, statusCode, durationSeconds) {
    const attributes = { method, route, status_code: String(statusCode) };
    httpRequests.add(1, attributes);
    httpDuration.record(durationSeconds, attributes);
}

module.exports = { recordNotification, recordAuditLog, recordHttpRequest };
