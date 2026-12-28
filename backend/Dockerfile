FROM maven:3-eclipse-temurin-25-noble AS build
WORKDIR /build

COPY pom.xml .
COPY src/ src/
RUN mvn --batch-mode --no-transfer-progress package

FROM eclipse-temurin:25-jre-noble
WORKDIR /app

COPY --from=build /build/target/aitu-awards-*.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
