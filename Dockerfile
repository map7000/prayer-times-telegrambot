FROM docker.io/library/amazoncorretto:26-alpine
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
ARG JAR_FILE=target/*.jar
COPY ${JAR_FILE} app.jar
ENV SERVER_PORT=8080
EXPOSE $SERVER_PORT
CMD ["java", "-jar", "app.jar"]
