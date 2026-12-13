const AuditLog = require('../models/auditLog.model');
const { recordAuditLog: recordAuditLogMetric } = require('../config/metrics');

// Called by the Kafka consumer (src/kafka/eventConsumer.js) for AUDIT_LOG events -
// this used to be an Express handler for POST /internal/audit-log, back when
// server-java called server-node over HTTP instead of publishing to Kafka.
async function recordAuditLog(payload) {
    const { actorUserId, actorRole, action, targetEmployeeId, details } = payload;
    const entry = await AuditLog.create({ actorUserId, actorRole, action, targetEmployeeId, details });
    recordAuditLogMetric(action);
    return entry;
}

async function listAuditLog(req, res, next) {
    try {
        const filter = {};
        if (req.query.employeeId) {
            filter.targetEmployeeId = Number(req.query.employeeId);
        }
        const entries = await AuditLog.find(filter).sort({ timestamp: -1 }).limit(200);
        res.json(entries);
    } catch (err) {
        next(err);
    }
}

module.exports = { recordAuditLog, listAuditLog };
