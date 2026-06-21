ARG SERVICE_NAME

FROM gradle:8-jdk21 AS build
ARG SERVICE_NAME
WORKDIR /app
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
