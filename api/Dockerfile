# --- Étape 1 : compilation -------------------------------------------------
# Les dépendances sont résolues avant de copier les sources : tant que le pom
# ne change pas, Docker réutilise cette couche et le build ne retélécharge rien.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Les tests tournent en CI, sur un PostgreSQL éphémère ; les rejouer ici
# exigerait un démon Docker à l'intérieur du build.
RUN mvn -B -q clean package -DskipTests

# --- Étape 2 : exécution ---------------------------------------------------
# Seul le JRE est embarqué : ni Maven, ni JDK, ni dépôt local.
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Utilisateur non privilégié : un processus applicatif n'a aucune raison
# d'être root dans son conteneur.
RUN addgroup -S facturo && adduser -S facturo -G facturo
USER facturo

COPY --from=build --chown=facturo:facturo /build/target/*.jar app.jar

EXPOSE 8080

# La plupart des hébergeurs imposent le port via $PORT.
ENV SERVER_PORT=8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
