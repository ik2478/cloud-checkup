# One Dockerfile for both services. Pick the module with --build-arg:
#   docker build --build-arg MODULE=tools -t cloud-checkup-tools:dev .
#   docker build --build-arg MODULE=agent -t cloud-checkup-agent:dev .
#
# For EKS (x86 nodes) from an Apple Silicon Mac, add --platform linux/amd64.
# The build stage still runs natively ($BUILDPLATFORM) because a jar runs on any CPU,
# so only the small runtime stage is built for the target platform.

FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build
ARG MODULE
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY agent ./agent
COPY tools ./tools
# bootJar builds the runnable jar. Skip any "-plain" jar so exactly one file is copied.
# The cache mount keeps Gradle and its dependencies between builds, so rebuilds are faster.
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew :${MODULE}:bootJar --no-daemon -x test \
 && find ${MODULE}/build/libs -name "${MODULE}-*.jar" ! -name "*-plain.jar" -exec cp {} /app.jar \;

FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 app
USER 10001
WORKDIR /app
COPY --from=build /app.jar app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
