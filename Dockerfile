ARG SERVICE_NAME

FROM gradle:8-jdk21 AS build
ARG SERVICE_NAME
WORKDIR /app

# Cache dependencies: copy only build config files first
COPY build.gradle settings.gradle gradlew ./
COPY gradle gradle
RUN mkdir -p common user-service document-service collaboration-service storage-service
COPY common/build.gradle common/
COPY user-service/build.gradle user-service/
COPY document-service/build.gradle document-service/
COPY collaboration-service/build.gradle collaboration-service/
COPY storage-service/build.gradle storage-service/
RUN gradle :${SERVICE_NAME}:dependencies --no-daemon

# Build with source
COPY . .
RUN gradle :${SERVICE_NAME}:bootJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
ARG SERVICE_NAME
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /app/${SERVICE_NAME}/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
