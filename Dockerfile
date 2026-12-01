FROM node:22-alpine AS frontend
WORKDIR /build/frontend
COPY frontend/campus-secondhand/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/campus-secondhand/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-17 AS backend
WORKDIR /build/backend
COPY afterend/campussecondhand/pom.xml ./
COPY afterend/campussecondhand/src/ ./src/
COPY --from=frontend /build/frontend/dist/ ./src/main/resources/static/
RUN mvn -B -ntp package -DskipTests

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN groupadd --system market && useradd --system --gid market market
COPY --from=backend --chown=market:market /build/backend/target/campussecondhand-0.0.1-SNAPSHOT.jar /app/app.jar
USER market
ENV SPRING_PROFILES_ACTIVE=cloud
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=32m -XX:MaxDirectMemorySize=32m -Xss256k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
