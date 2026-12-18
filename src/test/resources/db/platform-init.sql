-- Reproduces, for tests and local runs, the step of the platform pipeline
-- nodo-aux-db-schema-pipelines.yml that prepares the observability schema (run as administrator).
-- The pg_cron maintenance job is not reproduced: tests call partman.run_maintenance directly.

CREATE ROLE observability LOGIN PASSWORD 'observability';

DO $$
BEGIN
  EXECUTE format('GRANT CONNECT, TEMPORARY ON DATABASE %I TO observability', current_database());
END
$$;

CREATE SCHEMA observability AUTHORIZATION observability;

CREATE SCHEMA partman;
CREATE EXTENSION pg_partman SCHEMA partman;

-- Grants recommended by Azure for the role that runs pg_partman.
GRANT ALL ON SCHEMA partman TO observability;
GRANT ALL ON ALL TABLES IN SCHEMA partman TO observability;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA partman TO observability;
GRANT EXECUTE ON ALL PROCEDURES IN SCHEMA partman TO observability;

