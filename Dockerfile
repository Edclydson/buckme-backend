FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B
COPY src ./src
RUN ./mvnw package -DskipTests -B

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S buckme && adduser -S buckme -G buckme
COPY --from=build /app/target/*.jar app.jar
USER buckme
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
