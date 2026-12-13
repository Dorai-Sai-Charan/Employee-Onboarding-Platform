const express = require('express');
const { gatewayAuth, requireRole } = require('../middleware/gatewayAuth');
const { listNotifications } = require('../controllers/notification.controller');

const router = express.Router();

// Read-only visibility for HR/Admin into what's been sent (demo/debug aid).
router.get('/', gatewayAuth, requireRole('HR_ADMIN'), listNotifications);

module.exports = router;
