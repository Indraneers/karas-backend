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
# PATCH_WEEK (set by the deploy workflow) busts this layer's cache once a week -> fresh OS fixes
ARG PATCH_WEEK
RUN apt-get update && apt-get -y upgrade && rm -rf /var/lib/apt/lists/*
ARG JAR_FILE=/usr/app/target/*.jar
COPY --from=build $JAR_FILE /app/runner.jar

# Copy SQL migration files
COPY /migrations/*.sql /app/migrations/

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/runner.jar"]
