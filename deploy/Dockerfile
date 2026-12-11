# Public demo of joinable-table-search: `jts serve` on the full index.
# Build from the root of the repository (the code is copied, not cloned):
#   docker build -f deploy/Dockerfile -t jts-demo .
# The archive is downloaded from the Mentor repository and checked against the SHA-256 of
# README.md; the index is built once, while the image is built (the archive is not kept).
# `jts serve` answers only on the loopback address (DemoServer): Caddy, on the same host network,
# is the only service reachable from outside (deploy/compose.yaml).

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre AS index
ARG ARCHIVE=https://gitlab.com/Rm3UofA/Mentor/Datasets/-/raw/master/tables.tar.gz
ARG SHA256=50f467d250a303df9e331828ffc10ddd97807277a5b6db99b5f6c20eaf5f0fd0
WORKDIR /work
COPY --from=build /src/target/jts.jar ./
RUN curl -fsSL -o tables.tar.gz "$ARCHIVE" \
    && echo "$SHA256  tables.tar.gz" | sha256sum -c - \
    && java -Xmx2500m -jar jts.jar index tables.tar.gz /work/index/full \
    && rm tables.tar.gz

FROM eclipse-temurin:21-jre
RUN useradd -m jts
USER jts
WORKDIR /home/jts
COPY --from=build --chown=jts /src/target/jts.jar ./
COPY --from=index --chown=jts /work/index ./index
EXPOSE 8080
CMD ["java", "-Xmx1g", "-jar", "jts.jar", "serve", "index/full", "--port", "8080"]
