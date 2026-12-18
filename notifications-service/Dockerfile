FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew gradle.properties settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
COPY contracts/build.gradle.kts ./contracts/build.gradle.kts
COPY contracts/src/main ./contracts/src/main
COPY users-service/build.gradle.kts ./users-service/build.gradle.kts
COPY users-service/src/main ./users-service/src/main
COPY events-service/build.gradle.kts ./events-service/build.gradle.kts
COPY events-service/src/main ./events-service/src/main
COPY notifications-service/build.gradle.kts ./notifications-service/build.gradle.kts
COPY notifications-service/src/main ./notifications-service/src/main
COPY integration-tests/build.gradle.kts ./integration-tests/build.gradle.kts
RUN chmod +x gradlew
RUN --mount=type=cache,target=/root/.gradle,sharing=locked ./gradlew :notifications-service:bootJar --no-daemon --console=plain

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN if ! command -v curl >/dev/null; then apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*; fi \
    && groupadd --system sobralis && useradd --system --gid sobralis sobralis
COPY --from=build /workspace/notifications-service/build/libs/app.jar app.jar
USER sobralis
EXPOSE 8082 9092
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=65", "-jar", "app.jar"]
