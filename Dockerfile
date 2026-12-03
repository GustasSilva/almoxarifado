FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 almox
COPY --from=build /src/target/*.jar app.jar
USER almox
# Datas gravadas no horário de Goiás, não em UTC
ENV JAVA_TOOL_OPTIONS="-Duser.timezone=America/Sao_Paulo"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
