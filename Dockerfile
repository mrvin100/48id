# Stage 1: Build
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
ARG BUILD_TIMESTAMP
RUN echo "Building at: $BUILD_TIMESTAMP"
COPY gradle/ gradle/
COPY gradlew build.gradle settings.gradle ./
RUN ./gradlew dependencies --no-daemon || true
COPY src/ src/
RUN ./gradlew clean bootJar --no-daemon -x test
# Unpack the jar: the JVM then loads classes straight from plain jars,
# which starts the application noticeably faster than the nested fat jar.
RUN java -Djarmode=tools -jar build/libs/*.jar extract --destination /app/extracted \
    && mv /app/extracted/*.jar /app/extracted/app.jar

# Stage 2: Runtime
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/extracted/ ./
EXPOSE 8080
# Sized for a small instance (512 MB, a fraction of a CPU):
# - heap at 45% of the container's memory leaves room for class metadata, threads
#   and native memory, so the whole process stays under the limit;
# - the serial collector and the C1 compiler alone start faster and use less memory;
# - smaller thread stacks and code cache trim the rest.
# These flags come after JAVA_TOOL_OPTIONS, so they win over the same flags set there.
ENTRYPOINT ["java", "-XX:+UseSerialGC", "-XX:MaxRAMPercentage=45", "-XX:TieredStopAtLevel=1", \
    "-Xss512k", "-XX:ReservedCodeCacheSize=48m", "-jar", "app.jar"]
