FROM maven:3.10.2-eclipse-temurin-27-alpine AS build
WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

RUN apk upgrade --no-cache \
    && addgroup -S teamflow && adduser -S teamflow -G teamflow \
    && apk add --no-cache wget

COPY --from=build /app/target/*.jar app.jar
RUN chown teamflow:teamflow app.jar

USER teamflow
EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
