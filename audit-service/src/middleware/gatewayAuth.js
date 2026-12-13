const { UnauthorizedError, ForbiddenError } = require('./errorHandler');

// Replaces the old jwtAuth.js self-JWT-verification. Per the microservices
// split, api-gateway is now the ONLY thing that validates the real JWT
// (Authorization: Bearer ...) - it then forwards identity as headers on the
// proxied request. This service just trusts those headers, gated by a shared
// internal secret so a client can't bypass the gateway and forge them by
// hitting this service directly (see CONTRACTS.md §2).
function gatewayAuth(req, res, next) {
    const gatewaySecret = req.header('X-Gateway-Secret');
    if (!gatewaySecret || gatewaySecret !== process.env.GATEWAY_INTERNAL_SECRET) {
        return next(new UnauthorizedError('Missing or invalid gateway authentication'));
    }

    const userId = req.header('X-User-Id');
    if (!userId) {
        return next(new UnauthorizedError('Missing user identity'));
    }

    req.user = {
        userId: Number(userId),
        email: req.header('X-User-Email'),
        role: req.header('X-User-Role'),
        employeeId: (() => {
            const v = Number(req.header('X-User-Employee-Id'));
            return v > 0 ? v : null;
        })(),
    };
    next();
}

function requireRole(...roles) {
    return (req, res, next) => {
        if (!req.user || !roles.includes(req.user.role)) {
            return next(new ForbiddenError('You do not have access to this resource'));
        }
        next();
    };
}

module.exports = { gatewayAuth, requireRole };
