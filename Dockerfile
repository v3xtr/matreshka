FROM eclipse-temurin:26-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 appuser && useradd --system --uid 10001 --gid appuser --no-create-home appuser
WORKDIR /app
COPY build/libs/*.jar app.jar
USER appuser
ENTRYPOINT ["java","-jar","app.jar"]
