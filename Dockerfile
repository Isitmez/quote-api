# --- Build stage: full JDK + Maven, thrown away after the build ---
FROM eclipse-temurin:21.0.13.1_2-jdk AS build
WORKDIR /src
# Dependencies first: this layer is reused until pom.xml changes
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B dependency:go-offline
COPY src src
# Tests run in the CI "test" stage, not here
RUN ./mvnw -B -DskipTests package

# --- Runtime stage: only a JRE and the jar ---
FROM eclipse-temurin:21.0.13.1_2-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=build /src/target/quote-api-*.jar app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s \
  CMD curl -fs http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
