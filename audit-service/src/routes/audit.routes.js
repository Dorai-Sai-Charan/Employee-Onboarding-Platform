const express = require('express');
const { gatewayAuth, requireRole } = require('../middleware/gatewayAuth');
const { listAuditLog } = require('../controllers/auditLog.controller');

const router = express.Router();

// Read-only view for HR/Admin (FM-08) - the React "Audit Log" screen.
router.get('/', gatewayAuth, requireRole('HR_ADMIN'), listAuditLog);

module.exports = router;
