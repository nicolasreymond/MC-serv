# Build stage
# Le jar est independant de l'architecture : on le compile une seule fois sur
# la plateforme du builder (pas d'emulation QEMU pour Maven), puis on le copie
# dans l'image runtime de chaque architecture cible (amd64, arm64).
FROM --platform=$BUILDPLATFORM docker.io/library/maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

# Runtime stage
FROM docker.io/library/eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /build/target/MC-serv.jar ./MC-serv.jar
EXPOSE 7000
ENTRYPOINT ["java", "-jar", "MC-serv.jar"]
CMD ["server"]
