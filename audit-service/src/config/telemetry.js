// Must be loaded before Express, Mongoose, KafkaJS, and Eureka so automatic
// instrumentation can patch those libraries before they are imported.
const serviceName = process.env.OTEL_SERVICE_NAME || 'audit-service';
process.env.OTEL_SERVICE_NAME = serviceName;
process.env.OTEL_EXPORTER_OTLP_ENDPOINT = process.env.OTEL_EXPORTER_OTLP_ENDPOINT || 'http://otel-collector:4318';
process.env.OTEL_TRACES_EXPORTER = process.env.OTEL_TRACES_EXPORTER || 'otlp';
process.env.OTEL_METRICS_EXPORTER = process.env.OTEL_METRICS_EXPORTER || 'otlp';
process.env.OTEL_EXPORTER_OTLP_PROTOCOL = process.env.OTEL_EXPORTER_OTLP_PROTOCOL || 'http/protobuf';
process.env.OTEL_RESOURCE_ATTRIBUTES = [
    process.env.OTEL_RESOURCE_ATTRIBUTES,
    'deployment.environment=local',
].filter(Boolean).join(',');

const { NodeSDK } = require('@opentelemetry/sdk-node');
const { getNodeAutoInstrumentations } = require('@opentelemetry/auto-instrumentations-node');
const { OTLPMetricExporter } = require('@opentelemetry/exporter-metrics-otlp-proto');
const { PeriodicExportingMetricReader } = require('@opentelemetry/sdk-metrics');

const metricExporter = new OTLPMetricExporter();
const metricReader = new PeriodicExportingMetricReader({
    exporter: metricExporter,
    exportIntervalMillis: 15000,
});

const sdk = new NodeSDK({
    metricReader,
    instrumentations: [
        getNodeAutoInstrumentations({
            '@opentelemetry/instrumentation-fs': { enabled: false },
        }),
    ],
});

sdk.start();
console.log(`OpenTelemetry initialized for ${serviceName}`);

process.on('SIGTERM', () => {
    sdk.shutdown()
        .catch((error) => console.error('OpenTelemetry shutdown failed:', error))
        .finally(() => process.exit(0));
});

module.exports = sdk;
