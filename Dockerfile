#
# Build stage
#
FROM eclipse-temurin:25-jdk AS build
ENV HOME=/usr/app
RUN mkdir -p $HOME
WORKDIR $HOME
ADD . $HOME
RUN --mount=type=cache,target=/root/.m2 ./mvnw -f $HOME/pom.xml clean package -DskipTests

#
# Package stage
#
FROM eclipse-temurin:25-jre
ARG JAR_FILE=/usr/app/target/*.jar
COPY --from=build $JAR_FILE /app/runner.jar

# Copy SQL migration files
COPY /migrations/*.sql /app/migrations/

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/runner.jar"]
