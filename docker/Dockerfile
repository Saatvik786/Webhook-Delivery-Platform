# Runtime image. Build jars on the host first: mvn -DskipTests package
FROM eclipse-temurin:25-jre
ARG JAR_FILE
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
COPY ${JAR_FILE} app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
