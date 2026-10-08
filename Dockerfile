# 1) Derleme: kaynak koddan çalıştırılabilir jar üretir
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Windows'tan kopyalanırsa satır sonu bozulmasın
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

# 2) Çalıştırma: sadece Java ve jar (küçük ve güvenli)
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 uygulama && mkdir -p /app/uploads && chown uygulama /app/uploads
COPY --from=build /build/target/FurkanileMatematik-*.jar app.jar
USER uygulama
ENV SPRING_PROFILES_ACTIVE=prod \
    TZ=Europe/Istanbul \
    UPLOAD_DIR=/app/uploads
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
