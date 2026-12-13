const nodemailer = require('nodemailer');

// Falls back to a JSON/console transport when no SMTP host is configured, so
// the service still runs (and still records the notification) on a laptop
// with no real mail server - it just logs what would have been sent.
function buildTransport() {
    if (process.env.SMTP_HOST) {
        return nodemailer.createTransport({
            host: process.env.SMTP_HOST,
            port: Number(process.env.SMTP_PORT) || 587,
            auth: process.env.SMTP_USER ? { user: process.env.SMTP_USER, pass: process.env.SMTP_PASS } : undefined,
        });
    }
    console.warn('SMTP_HOST not set - emails will be logged to the console instead of sent.');
    return nodemailer.createTransport({ jsonTransport: true });
}

const transporter = buildTransport();
const FROM_ADDRESS = process.env.SMTP_FROM || 'EOP <no-reply@eop.local>';

async function sendMail({ to, subject, text }) {
    const info = await transporter.sendMail({ from: FROM_ADDRESS, to, subject, text });
    if (info.message) {
        // jsonTransport (no SMTP_HOST configured) never actually delivers this -
        // print the full body here so a temp password isn't otherwise unreachable.
        console.log(`\n[mailer:dev] SMTP_HOST not set - no real email was sent. Would send to ${to}:\nSubject: ${subject}\n${text}\n`);
    }
    return info;
}

module.exports = { sendMail };
