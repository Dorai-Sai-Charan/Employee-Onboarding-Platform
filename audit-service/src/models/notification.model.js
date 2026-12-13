const mongoose = require('mongoose');

const notificationSchema = new mongoose.Schema({
    type: { type: String, required: true, enum: ['CREDENTIAL_EMAIL', 'REMINDER', 'PASSWORD_RESET'] },
    recipientEmail: { type: String, required: true },
    recipientRole: { type: String, enum: ['HR_ADMIN', 'NEW_HIRE', 'MANAGER', 'IT'], default: null },
    relatedEmployeeId: { type: Number, default: null },
    message: { type: String, required: true },
    status: { type: String, required: true, enum: ['PENDING', 'SENT', 'FAILED'], default: 'PENDING' },
    createdAt: { type: Date, default: Date.now },
    sentAt: { type: Date, default: null },
});

notificationSchema.index({ status: 1 });

module.exports = mongoose.model('Notification', notificationSchema);
