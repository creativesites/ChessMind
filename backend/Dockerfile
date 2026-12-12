# chessmind-api container (Cloud Run). Build from the repository root:
#   docker build -f backend/Dockerfile -t chessmind-api .
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY shared/chess shared/chess
COPY backend backend
WORKDIR /src/backend
RUN ./gradlew --no-daemon :api:installDist -x test

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
COPY --from=build /src/backend/api/build/install/api /app
USER 10001
ENV PORT=8080
EXPOSE 8080
# Cloud Run sets PORT and the FIREBASE_* variables on the service; no credentials are baked into the image.
ENTRYPOINT ["/app/bin/api"]
