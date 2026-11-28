# syntax=docker/dockerfile:1
#
# Backend image: built with JDK 25, runs on the smaller JRE 25.
# The base images exist for amd64 (laptops, CI) and arm64 (Oracle Ampere server).
#
#   docker build -t agritech-backend backend/
#   docker buildx build --platform linux/arm64 -t agritech-backend:arm64 --load backend/
#
# Tests are not run here: CI runs them on every pull request.

# ---- Stage 1: build the jar ---------------------------------------------------
# Runs on the build machine's own CPU ($BUILDPLATFORM), also when the image is for arm64:
# the jar is plain Java bytecode (no native libraries), so it runs on any CPU. Only stage 2
# is arm64, which keeps the arm64 build fast on amd64 CI runners (no emulated Maven build).
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk-noble AS build
WORKDIR /workspace

# Dependencies first: this slow step is cached and only runs again when pom.xml changes
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -q dependency:go-offline

COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -q package -DskipTests

# Split the jar into layers (libraries change rarely, our code often), so image updates stay small
RUN java -Djarmode=tools -jar target/agritech-connect-*.jar extract --layers --launcher --destination extracted

# ---- Stage 2: run -------------------------------------------------------------
FROM eclipse-temurin:25-jre-noble
WORKDIR /app

# Never run as root inside the container
RUN groupadd --system app && useradd --system --gid app --no-create-home --shell /usr/sbin/nologin app

COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER app
EXPOSE 8080

# Use up to 75% of the container's memory; stop (and get restarted) instead of limping on after OutOfMemory
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

# Healthy = /health answers "200" (the app is up and can reach PostgreSQL and Valkey; it answers
# 503 if not). It shows no details. Metrics stay on the private port 9091 (docs/monitoring/metrics.md).
# The JRE image has no curl, so bash's built-in /dev/tcp sends the request (no extra packages).
HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=5 \
	CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /health HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && head -n 1 <&3 | grep -q ' 200 '"]

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
