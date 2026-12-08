FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn --batch-mode dependency:go-offline
COPY src ./src
RUN mvn --batch-mode -Pcontainer -DskipTests package

FROM eclipse-temurin:17-jre-jammy
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 wallet \
    && useradd --uid 10001 --gid wallet --no-create-home wallet
WORKDIR /app
COPY --from=build --chown=wallet:wallet /app/target/*.jar app.jar
USER wallet
ENV SERVER_PORT=8082
EXPOSE 8082
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD curl --fail --silent http://127.0.0.1:8082/api/auth/csrf > /dev/null || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
