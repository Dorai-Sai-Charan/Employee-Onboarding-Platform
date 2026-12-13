const { getConsumer } = require('../config/kafka');
const { recordAuditLog } = require('../controllers/auditLog.controller');
const { handleCredentialEmail, handlePasswordResetEmail, handleReminder } = require('../controllers/notification.controller');

const TOPIC = 'eop-events';

// Replaces the old /internal/* REST endpoints server-java used to call directly -
// server-java now publishes one event per action to this topic instead, so a down
// server-node no longer silently drops audit-log entries or emails (see
// NodeIntegrationService.java on the Java side).
const HANDLERS = {
    AUDIT_LOG: recordAuditLog,
    CREDENTIAL_EMAIL: handleCredentialEmail,
    PASSWORD_RESET: handlePasswordResetEmail,
    REMINDER: handleReminder,
};

async function startEventConsumer() {
    const consumer = getConsumer();
    await consumer.connect();
    await consumer.subscribe({ topic: TOPIC, fromBeginning: false });

    await consumer.run({
        eachMessage: async ({ message }) => {
            let event;
            try {
                event = JSON.parse(message.value.toString());
            } catch (err) {
                console.error(`Failed to parse Kafka message on ${TOPIC}: ${err.message}`);
                return;
            }

            const handler = HANDLERS[event.type];
            if (!handler) {
                console.warn(`No handler for event type "${event.type}" on ${TOPIC}`);
                return;
            }

            try {
                await handler(event.payload);
            } catch (err) {
                console.error(`Failed to handle ${event.type} event: ${err.message}`);
            }
        },
    });

    console.log(`Kafka consumer subscribed to "${TOPIC}" (group: server-node)`);
}

module.exports = { startEventConsumer };
