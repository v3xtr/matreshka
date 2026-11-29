FROM eclipse-temurin:26-jre-jammy
RUN groupadd --system --gid 10001 appuser && useradd --system --uid 10001 --gid appuser --no-create-home appuser
WORKDIR /app
COPY --chown=appuser:appuser build/libs/*.jar app.jar
USER appuser
ENTRYPOINT ["java","-jar","app.jar"]
