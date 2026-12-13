const mongoose = require('mongoose');

const auditLogSchema = new mongoose.Schema({
    timestamp: { type: Date, default: Date.now },
    actorUserId: { type: Number, required: true },
    actorRole: { type: String, required: true, enum: ['HR_ADMIN', 'NEW_HIRE', 'MANAGER', 'IT'] },
    action: { type: String, required: true },
    targetEmployeeId: { type: Number, default: null },
    details: { type: mongoose.Schema.Types.Mixed, default: {} },
});

auditLogSchema.index({ targetEmployeeId: 1, timestamp: -1 });

module.exports = mongoose.model('AuditLog', auditLogSchema);
