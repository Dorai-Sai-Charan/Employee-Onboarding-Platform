const morgan = require('morgan');

// Logging as middleware: this is just a configured morgan instance,
// mounted with app.use() in server.js like any other middleware.
// 'dev' format prints "METHOD url status - response-time ms" per request.
const requestLogger = morgan('dev');

module.exports = requestLogger;
