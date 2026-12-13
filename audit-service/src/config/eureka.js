const { Eureka } = require('eureka-js-client');

// Lightweight Eureka client registration so audit-service is discoverable by
// api-gateway's `lb://audit-service` route (see CONTRACTS.md §1). This is
// infrastructure (service discovery), not one of the excluded Service 4
// features - it just lets the gateway find this instance instead of a
// hardcoded localhost:5001 URL.
const PORT = Number(process.env.PORT) || 5001;
const EUREKA_HOST = process.env.EUREKA_HOST || 'localhost';
const EUREKA_PORT = Number(process.env.EUREKA_PORT) || 8761;
const INSTANCE_HOST = process.env.INSTANCE_HOST || 'localhost';

const client = new Eureka({
    instance: {
        app: 'AUDIT-SERVICE',
        hostName: INSTANCE_HOST,
        ipAddr: INSTANCE_HOST,
        port: {
            '$': PORT,
            '@enabled': true,
        },
        vipAddress: 'audit-service',
        statusPageUrl: `http://${INSTANCE_HOST}:${PORT}/health`,
        dataCenterInfo: {
            '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo',
            name: 'MyOwn',
        },
    },
    eureka: {
        host: EUREKA_HOST,
        port: EUREKA_PORT,
        servicePath: '/eureka/apps/',
    },
});

// Local dev may start audit-service before eureka-server is up - registration
// failure should never crash this service, just warn and keep serving Kafka
// consumption/HTTP traffic directly.
function startEureka() {
    client.start((err) => {
        if (err) {
            console.warn(`Eureka registration failed (continuing without discovery): ${err.message}`);
        } else {
            console.log('Registered with Eureka as AUDIT-SERVICE');
        }
    });
}

function stopEureka() {
    client.stop((err) => {
        if (err) {
            console.warn(`Eureka de-registration failed: ${err.message}`);
        }
    });
}

module.exports = { startEureka, stopEureka };
