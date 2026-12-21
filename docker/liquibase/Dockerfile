# Ephemeral migration image: applies db/changelog to the H2 database on the shared data volume, then exits.
FROM liquibase/liquibase:5.0.5

# Required: the H2 version from pom.xml, recorded as a label (see .github/scripts/build-liquibase-image.sh).
ARG H2_VERSION

LABEL org.opencontainers.image.source=https://github.com/sanmibuh/tedee-auto \
      h2.version=${H2_VERSION}

# The driver jar is resolved and checksum-verified by Maven in the build script; the image never downloads it.
COPY --chown=liquibase:liquibase --chmod=644 target/liquibase/h2.jar /liquibase/lib/h2.jar

COPY --chown=liquibase:liquibase db/changelog /liquibase/changelog
COPY --chown=liquibase:liquibase src/main/resources/schema/outbox.sql /liquibase/changelog/schema/outbox.sql

# Pre-create the shared data directory and make the installation readable by the application's UID (65532:65532).
USER root
RUN chmod 755 /liquibase && install -d -o 65532 -g 65532 -m 755 /home/nonroot/data
USER 65532:65532

ENV LIQUIBASE_COMMAND_CHANGELOG_FILE=db.changelog-master.yaml \
    LIQUIBASE_COMMAND_URL=jdbc:h2:file:/home/nonroot/data/tedee

CMD ["update"]
