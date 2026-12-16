# Image de production. Maven compile l'ERP pendant la construction de l'image :
# Render n'a besoin d'aucun outil Java installe ailleurs.

# --- etape 1 : compilation -------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Les dependances d'abord : cette couche reste en cache tant que le pom ne
# change pas, les constructions suivantes sont bien plus rapides.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# La documentation part avec l'application (le pom la recopie dans
# static/docs) : sans cette ligne, le lien « Documentation » ne menerait nulle part.
COPY docs ./docs

RUN mvn -B -q clean package -DskipTests

# --- etape 2 : execution ---------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# On n'execute pas l'application en root.
RUN addgroup -S erp && adduser -S erp -G erp
USER erp

COPY --from=build /build/target/erp-maison-*.jar app.jar

ENV SPRING_PROFILES_ACTIVE=prod
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

EXPOSE 8080

# Render impose son port via la variable PORT.
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar app.jar"]
