# syntax=docker/dockerfile:1

# ---- build ----
FROM maven:3.10.0-eclipse-temurin-27 AS build
# Node (downloaded by frontend-maven-plugin) needs libatomic.
RUN apt-get update \
 && apt-get install -y --no-install-recommends libatomic1 \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace
COPY pom.xml .
COPY frontend/package.json frontend/package-lock.json frontend/
# Maven dependencies, Node and the npm packages get their own layers, reused until pom.xml or
# package-lock.json change. Node only exists in this stage.
RUN mvn -B -q dependency:go-offline \
 && mvn -B -q frontend:install-node-and-npm@install-node frontend:npm@npm-ci
COPY frontend ./frontend
COPY src ./src
# Tests run in CI (mvn verify and the Playwright job); the image build only packages,
# which includes the frontend's typecheck, lint and production build.
RUN mvn -B -q package -DskipTests

# ---- runtime ----
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build --chown=app:app /workspace/target/web-vulnerable-scanner.jar app.jar
USER app
ENV PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
