# Runs the API test suite in a fixed, reproducible environment.
# Tag and digest are both pinned: the tag says what it is, the digest guarantees it never changes.
FROM maven:3.10.0-eclipse-temurin-21@sha256:3e18d95a0a49d18aa5b075e5ee3c30a98078c382850467dcd4caa49bb7dc4038

WORKDIR /suite

# Dependencies first, in their own layer: it is rebuilt only when pom.xml changes, not on every
# test edit.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src

# Exec form, so Maven is PID 1, receives stop signals and its exit code fails the container.
# Results land in /suite/target; mount it (-v "$PWD/target:/suite/target") to keep them.
ENTRYPOINT ["mvn", "-B", "verify"]

# The API runs outside this container. host.docker.internal reaches the host on Docker Desktop;
# on Linux add --add-host=host.docker.internal:host-gateway. Override with any -Dapi.baseUri.
CMD ["-Dapi.baseUri=http://host.docker.internal:8080"]
