# maven:3.10.2-amazoncorretto-25-al2023
FROM maven@sha256:cff2fcc05d57ecaab71da8db855afc92e7d7277f8e6491c2810d7dcc3f2761cd AS buildtime
WORKDIR /build
COPY . .
RUN mvn clean package -Dmaven.test.skip=true

# amazoncorretto:25-alpine3.24
FROM amazoncorretto@sha256:1124f698f69d2185828dbd1a1ebeb9aee21884ac64bed7af3deeafd20b21a9dc AS builder
COPY --from=buildtime /build/target/*.jar application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# eclipse-temurin:25-jre
FROM eclipse-temurin@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a

RUN groupadd spring && useradd -g spring spring && mkdir /app && chown spring:spring /app
WORKDIR /app
USER spring:spring

COPY --chown=spring:spring  --from=builder extracted/dependencies/ ./
COPY --chown=spring:spring  --from=builder extracted/spring-boot-loader/ ./
COPY --chown=spring:spring  --from=builder extracted/snapshot-dependencies/ ./
# https://github.com/moby/moby/issues/37965#issuecomment-426853382
RUN true
COPY --chown=spring:spring  --from=builder extracted/application/ ./

EXPOSE 8080

# Execute the AOT cache training run (placeholder Entra and datasource values: the context only
# refreshes, no token is validated and Hibernate does not connect to the database)
RUN java -XX:AOTCacheOutput=app.aot \
    -Dspring.context.exit=onRefresh \
    -DENTRA_TENANT_ID=aot \
    -DENTRA_API_AUDIENCE=aot \
    -DOBSERVABILITY_DATASOURCE_URL=jdbc:postgresql://aot:5432/aot \
    -DOBSERVABILITY_DATASOURCE_USERNAME=aot \
    -DOBSERVABILITY_DATASOURCE_PASSWORD=aot \
    -Dspring.jpa.hibernate.ddl-auto=none \
    -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
    -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
    -jar application.jar

# Start the application jar with AOT cache enabled - this is not the uber jar used by the builder
# This jar only contains application code and references to the extracted jar files
# This layout is efficient to start up and AOT cache friendly
ENTRYPOINT ["java", "-XX:AOTCache=app.aot", "-jar", "application.jar"]
