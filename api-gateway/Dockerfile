FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B package -DskipTests
ARG OTEL_JAVA_AGENT_VERSION=2.5.0
RUN mvn -B dependency:get \
    -Dartifact=io.opentelemetry.javaagent:opentelemetry-javaagent:${OTEL_JAVA_AGENT_VERSION}:jar \
    -Dtransitive=false
FROM eclipse-temurin:17-jre-alpine
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
COPY --from=build /root/.m2/repository/io/opentelemetry/javaagent/opentelemetry-javaagent/2.5.0/opentelemetry-javaagent-2.5.0.jar /otel/opentelemetry-javaagent.jar
RUN chown 10001:10001 /otel/opentelemetry-javaagent.jar
ENV JAVA_TOOL_OPTIONS="-javaagent:/otel/opentelemetry-javaagent.jar"
USER 10001
EXPOSE 9000
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s CMD wget -qO- http://localhost:9000/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java","-jar","app.jar"]
