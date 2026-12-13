const Notification = require('../models/notification.model');
const { sendMail } = require('../config/mailer');
const { recordNotification } = require('../config/metrics');

async function dispatch(notification, subject) {
    try {
        await sendMail({ to: notification.recipientEmail, subject, text: notification.message });
        notification.status = 'SENT';
        notification.sentAt = new Date();
    } catch (err) {
        console.error(`Failed to send notification to ${notification.recipientEmail}: ${err.message}`);
        notification.status = 'FAILED';
    }
    await notification.save();
    recordNotification(notification.type, notification.status);
    return notification;
}

// The three handlers below are called by the Kafka consumer (src/kafka/eventConsumer.js) -
// these used to be Express handlers for POST /internal/notifications/*, back when
// server-java called server-node over HTTP instead of publishing to Kafka.

async function handleCredentialEmail(payload) {
    const { recipientEmail, fullName, employeeId, tempPassword } = payload;
    const message = `Welcome ${fullName}! Your Employee Onboarding Platform account has been created.\n\nLogin email: ${recipientEmail}\nTemporary password: ${tempPassword}\n\nFor security, please log in and change this temporary password immediately from your profile before doing anything else.\n\nOnce logged in, complete your profile.`;

    const notification = await Notification.create({
        type: 'CREDENTIAL_EMAIL',
        recipientEmail,
        recipientRole: 'NEW_HIRE',
        relatedEmployeeId: employeeId,
        message,
        status: 'PENDING',
    });

    return dispatch(notification, 'Welcome to Employee Onboarding Platform - your login details');
}

async function handlePasswordResetEmail(payload) {
    const { recipientEmail, fullName, newTempPassword } = payload;
    const message = `Hi ${fullName}, your Employee Onboarding Platform password has been reset.\n\nLogin email: ${recipientEmail}\nNew temporary password: ${newTempPassword}\n\nFor security, please log in and change this temporary password immediately from your profile.`;

    const notification = await Notification.create({
        type: 'PASSWORD_RESET',
        recipientEmail,
        message,
        status: 'PENDING',
    });

    return dispatch(notification, 'EOP - your password was reset');
}

async function handleReminder(payload) {
    const { recipientEmail, recipientRole, employeeId, message } = payload;

    const notification = await Notification.create({
        type: 'REMINDER',
        recipientEmail,
        recipientRole,
        relatedEmployeeId: employeeId,
        message,
        status: 'PENDING',
    });

    return dispatch(notification, 'EOP reminder: pending onboarding item');
}

async function listNotifications(req, res, next) {
    try {
        const filter = {};
        if (req.query.employeeId) {
            filter.relatedEmployeeId = Number(req.query.employeeId);
        }
        const notifications = await Notification.find(filter).sort({ createdAt: -1 }).limit(200);
        res.json(notifications);
    } catch (err) {
        next(err);
    }
}

module.exports = { handleCredentialEmail, handlePasswordResetEmail, handleReminder, listNotifications };
