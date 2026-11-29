FROM eclipse-temurin:26-jre-jammy

WORKDIR /app

RUN groupadd --system --gid 10001 appuser && useradd --system --uid 10001 --gid appuser --no-create-home --shell /usr/sbin/nologin appuser

COPY --chown=appuser:appuser build/libs/*.jar app.jar

USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
