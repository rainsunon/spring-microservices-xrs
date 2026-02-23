FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 4002 9002
ENTRYPOINT ["java", "-jar", "app.jar"]

