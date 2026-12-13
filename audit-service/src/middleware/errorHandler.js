// Custom error types - the Node/Express equivalent of the custom
// RuntimeException subclasses in server-java (EmployeeNotFoundException,
// TaskNotFoundException, InvalidOnboardingStateException). Each carries
// an HTTP status code so the centralized handler below knows what to
// respond with.

class AppError extends Error {
    constructor(message, statusCode) {
        super(message);
        this.statusCode = statusCode;
    }
}

class NotFoundError extends AppError {
    constructor(message) {
        super(message, 404);
    }
}

class ConflictError extends AppError {
    constructor(message) {
        super(message, 409);
    }
}

class BadRequestError extends AppError {
    constructor(message) {
        super(message, 400);
    }
}

class UnauthorizedError extends AppError {
    constructor(message) {
        super(message, 401);
    }
}

class ForbiddenError extends AppError {
    constructor(message) {
        super(message, 403);
    }
}

// Centralized error-handling middleware. Express recognizes this as an
// error handler specifically because it takes 4 parameters (err, req,
// res, next). Every controller forwards thrown errors here via
// next(err) instead of handling status codes itself - one place decides
// how errors become HTTP responses, the same role the try/catch in
// EmployeeOnboardingApplication's menu loop plays for the console app.
function errorHandler(err, req, res, next) {
    const statusCode = err.statusCode || 500;
    if (statusCode === 500) {
        console.error(err);
    }
    res.status(statusCode).json({ error: err.message || 'Internal server error' });
}

module.exports = { AppError, NotFoundError, ConflictError, BadRequestError, UnauthorizedError, ForbiddenError, errorHandler };
