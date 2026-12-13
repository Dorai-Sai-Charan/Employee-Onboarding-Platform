const { Kafka } = require('kafkajs');

const brokers = (process.env.KAFKA_BROKERS || 'localhost:9092').split(',');

const kafka = new Kafka({
    clientId: 'server-node',
    brokers,
});

function getConsumer() {
    return kafka.consumer({ groupId: 'server-node' });
}

module.exports = { getConsumer };
