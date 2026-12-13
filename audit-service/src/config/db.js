const mongoose = require('mongoose');

async function connectDb() {
    const url = process.env.MONGO_URL || 'mongodb://localhost:27017';
    const dbName = process.env.MONGO_DB_NAME || 'eop_audit';
    await mongoose.connect(url, { dbName });
    console.log(`Connected to MongoDB at ${url}, db=${dbName}`);
}

async function closeDb() {
    await mongoose.connection.close();
    console.log('MongoDB connection closed');
}

module.exports = { connectDb, closeDb };
