# syntax=docker/dockerfile:1
#
# One Dockerfile for both Spring Boot modules. docker-compose.yml builds it twice:
#   MODULE=api-service PORT=9301   and   MODULE=web-ui PORT=9300
# The build context is the repository root, because both modules share the root pom.xml.
#
# By hand:  docker build --build-arg MODULE=api-service --build-arg PORT=9301 -t nea-demo-api-service .

# ---- Build stage: JDK 21 and the Maven wrapper. No JDK or Maven is needed on the host. ----
FROM eclipse-temurin:21-jdk AS build
ARG MODULE
WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY api-service api-service
COPY web-ui web-ui

# The cache mount keeps Maven itself and all downloaded dependencies between builds, so only
# the first build downloads them. "locked" makes the two module builds take turns using it.
# Tests are skipped here: they need Docker (Testcontainers) and are run with ./mvnw test.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -ntp -pl ${MODULE} -am package -DskipTests \
    && cp ${MODULE}/target/${MODULE}-*.jar /workspace/app.jar

# ---- Runtime stage: JRE only, running as an unprivileged user. ----
FROM eclipse-temurin:21-jre-alpine
ARG PORT
RUN addgroup -S app && adduser -S -G app app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER app
EXPOSE ${PORT}
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
