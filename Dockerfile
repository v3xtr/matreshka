FROM eclipse-temurin:21-jre-jammy
RUN groupadd --system --gid 10001 appuser && useradd --system --uid 10001 --gid appuser --no-create-home appuser
WORKDIR /app
COPY build/libs/*.jar app.jar
USER appuser
ENTRYPOINT ["java","-jar","app.jar"]
