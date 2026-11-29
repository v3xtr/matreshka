FROM eclipse-temurin:26-jre-jammy

WORKDIR /app

RUN groupadd --system --gid 1002 appuser && \
    useradd --system --uid 1002 --gid appuser --no-create-home --shell /usr/sbin/nologin appuser

COPY --chown=appuser:appuser build/libs/*.jar app.jar

USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
