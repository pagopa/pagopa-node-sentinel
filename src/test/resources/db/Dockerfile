# PostgreSQL 16 with pg_partman, as on the Azure Flexible Server (tests and local runs).
FROM postgres:16
RUN apt-get update \
    && apt-get install -y --no-install-recommends postgresql-16-partman \
    && rm -rf /var/lib/apt/lists/*

