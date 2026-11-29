FROM eclipse-temurin:26-jre-jammy

WORKDIR /app

RUN groupadd --system --gid 1001 appuser && useradd --system --uid 1001 --gid appuser --no-create-home appuser

COPY --chown=appuser:appuser build/libs/*.jar app.jar

USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
