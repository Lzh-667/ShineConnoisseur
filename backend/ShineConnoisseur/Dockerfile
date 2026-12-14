# syntax=docker/dockerfile:1
ARG JAVA_BUILD_IMAGE=maven:3.9-eclipse-temurin-21
ARG JAVA_RUNTIME_IMAGE=eclipse-temurin:21-jre-alpine
FROM ${JAVA_BUILD_IMAGE} AS build
WORKDIR /app

COPY pom.xml .
COPY .mvn .mvn
COPY mvnw mvnw.cmd ./

RUN --mount=type=cache,target=/root/.m2/repository \
    mvn dependency:go-offline -B -q || true

COPY src src

RUN --mount=type=cache,target=/root/.m2/repository \
    mvn package -DskipTests -B

FROM ${JAVA_RUNTIME_IMAGE}
WORKDIR /app

RUN apk add --no-cache ca-certificates tzdata \
    && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone

RUN mkdir -p /app/uploads/images/avatar /app/uploads/images/poster /app/uploads/images/movie

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

HEALTHCHECK --interval=20s --timeout=5s --start-period=60s --retries=5 CMD wget -q -O /dev/null http://127.0.0.1:8080/v3/api-docs || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
