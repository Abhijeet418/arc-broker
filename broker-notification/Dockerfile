FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /build
COPY pom.xml .
COPY broker-gateway/pom.xml broker-gateway/pom.xml
COPY broker-auth/pom.xml broker-auth/pom.xml
COPY broker-wallet/pom.xml broker-wallet/pom.xml
COPY broker-order/pom.xml broker-order/pom.xml
COPY broker-trade/pom.xml broker-trade/pom.xml
COPY broker-portfolio/pom.xml broker-portfolio/pom.xml
COPY broker-market-data/pom.xml broker-market-data/pom.xml
COPY broker-gtt/pom.xml broker-gtt/pom.xml
COPY broker-notification/pom.xml broker-notification/pom.xml
RUN mvn dependency:go-offline -pl broker-notification -am
COPY broker-notification/src broker-notification/src
RUN mvn package -pl broker-notification -am -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/broker-notification/target/*.jar app.jar
EXPOSE 8088
ENTRYPOINT ["java", "-jar", "app.jar"]
