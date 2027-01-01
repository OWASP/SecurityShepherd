ARG TOMCAT_DOCKER_VERSION

# Builds the WAR, so that an image needs nothing but the repository. The WAR runs on any platform, so
# it's never built under emulation.
FROM --platform=$BUILDPLATFORM maven:3.10.2-eclipse-temurin-27 AS war
# The commit's time, for the WAR's timestamps. With it, every build of a commit makes the same WAR.
ARG SOURCE_DATE_EPOCH
WORKDIR /build
COPY pom.xml .env ./
COPY .mvn .mvn
COPY src src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B package -Dmaven.test.skip=true -Dcyclonedx.skip=true \
      ${SOURCE_DATE_EPOCH:+-Dproject.build.outputTimestamp=$SOURCE_DATE_EPOCH}

FROM docker AS builder
ARG DB_DRIVER=org.mariadb.jdbc.Driver
ARG DB_SCHEMA=core
ARG DB_USER
ARG DB_PASS
ARG MARIADB_URI
ARG MONGO_HOST
ARG MONGO_PORT
ARG MONGO_CONN_TIMEOUT
ARG MONGO_SOCK_TIMEOUT
ARG MONGO_SVR_TIMEOUT

USER root
WORKDIR /workdir

COPY --from=war /build/target/owaspSecurityShepherd.war ROOT.war
COPY docker/tomcat/serverxml.patch serverxml.patch
COPY docker/tomcat/webxml.patch webxml.patch

RUN printf "databaseConnectionURL=$MARIADB_URI/\nDriverType=$DB_DRIVER\ndatabaseSchema=$DB_SCHEMA\ndatabaseUsername=$DB_USER\ndatabasePassword=$DB_PASS\ndatabaseOptions=useUnicode=true&character_set_server=utf8mb4\n" >> database.properties
RUN printf "connectionHost=$MONGO_HOST\nconnectionPort=$MONGO_PORT\ndatabaseName=shepherdGames\nconnectTimeout=$MONGO_CONN_TIMEOUT\nsocketTimeout=$MONGO_SOCK_TIMEOUT\nserverSelectionTimeout=$MONGO_SVR_TIMEOUT"  >> mongo.properties

FROM tomcat:${TOMCAT_DOCKER_VERSION}
COPY --from=builder /workdir/ROOT.war /usr/local/tomcat/webapps/
COPY --from=builder /workdir/serverxml.patch /usr/local/tomcat/conf/
COPY --from=builder /workdir/webxml.patch /usr/local/tomcat/conf/
COPY --from=builder /workdir/database.properties /usr/local/tomcat/conf/
COPY --from=builder /workdir/mongo.properties /usr/local/tomcat/conf/
COPY docker/tomcat/entrypoint.sh /usr/local/bin/shepherd-entrypoint.sh

# The image ships no TLS keystore: shepherd-entrypoint.sh generates one in conf/ on the first start,
# and server.xml reads these from the environment. The defaults match .env. TLS_KEYSTORE_PASS has
# none, so the entrypoint generates a password when it isn't set.
ENV TLS_KEYSTORE_FILE=shepherdKeystore.p12 \
    ALIAS=tomcat \
    HTTPS_PORT=443 \
    DNAME="CN=localhost,OU=SecurityShepherd,O=OWASP"

ENV RUN_USER tomcat
# upgrade picks up Ubuntu security fixes released since the base image was built (#1038)
RUN apt-get -qq update && apt-get -y upgrade && apt-get install -y patch libargon2-1
RUN adduser --system --group ${RUN_USER} --home ${CATALINA_HOME}
RUN chown -R ${RUN_USER}:${RUN_GROUP} $CATALINA_HOME
USER ${RUN_USER}

RUN rm -rf /usr/local/tomcat/webapps/ROOT
RUN patch /usr/local/tomcat/conf/server.xml /usr/local/tomcat/conf/serverxml.patch
RUN patch /usr/local/tomcat/conf/web.xml /usr/local/tomcat/conf/webxml.patch
# Lets server.xml use ${NAME} for environment variables
RUN echo "org.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource" \
      >> /usr/local/tomcat/conf/catalina.properties

EXPOSE 8080 8443
ENTRYPOINT ["/usr/local/bin/shepherd-entrypoint.sh"]
CMD ["catalina.sh", "run"]
