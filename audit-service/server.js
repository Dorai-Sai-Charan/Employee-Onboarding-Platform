require('dotenv').config();
require('./src/config/telemetry');

const express = require('express');
const cors = require('cors');
const { connectDb } = require('./src/config/db');
const requestLogger = require('./src/middleware/requestLogger');
const { errorHandler } = require('./src/middleware/errorHandler');
const { startEventConsumer } = require('./src/kafka/eventConsumer');
const { startEureka } = require('./src/config/eureka');
const { recordHttpRequest } = require('./src/config/metrics');
const auditRoutes = require('./src/routes/audit.routes');
const notificationRoutes = require('./src/routes/notification.routes');

const app = express();
const PORT = process.env.PORT || 5001;

app.use(cors());
app.use(express.json());
app.use((req, res, next) => {
    const startedAt = process.hrtime.bigint();
    res.on('finish', () => {
        const durationSeconds = Number(process.hrtime.bigint() - startedAt) / 1e9;
        recordHttpRequest(req.method, req.route?.path || req.path, res.statusCode, durationSeconds);
    });
    next();
});
app.use(requestLogger);

app.get('/health', (req, res) => res.json({ status: 'ok' }));

app.use('/api/audit-log', auditRoutes);
app.use('/api/notifications', notificationRoutes);

app.use(errorHandler);

async function start() {
    await connectDb();
    await startEventConsumer();
    startEureka(); // non-blocking: logs a warning and keeps serving if eureka-server isn't up yet
    app.listen(PORT, () => console.log(`EOP audit-service listening on port ${PORT}`));
}

start().catch((err) => {
    console.error('Failed to start server:', err);
    process.exit(1);
});
