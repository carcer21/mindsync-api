# Phase 1: build the jar with Maven and JDK 21
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# Tests need Docker (Testcontainers), so they run before the build: ./mvnw verify
RUN mvn -B -q package -DskipTests
# Separate the application from its libraries: Java can only cache classes from plain jars
RUN cp target/*.jar app.jar && java -Djarmode=tools -jar app.jar extract --destination app

# Phase 2: only the JRE and the application
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /build/app .
ENV SPRING_PROFILES_ACTIVE=prod
# Training run: starts once without database, saves the loaded classes in app.jsa and exits.
# The values are placeholders and only exist during this step.
RUN DB_URL=jdbc:postgresql://unused/unused DB_USER=unused DB_PASSWORD=unused \
    JWT_SECRET=placeholder-only-for-this-build-step \
    java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
    -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
    -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
    -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
    -jar app.jar
USER app
EXPOSE 8080
# TieredStopAtLevel=1: only the light JIT compiler, which starts much faster on a small CPU
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-XX:TieredStopAtLevel=1", "-jar", "app.jar"]
