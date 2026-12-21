-- Runs once, when the Postgres container starts with an EMPTY data volume (the image runs every file in
-- /docker-entrypoint-initdb.d/ only then). On an existing volume it is skipped: create the database by
-- hand with "docker compose exec postgres createdb -U mintwise knowledge".
--
-- "money" is created by POSTGRES_DB in compose.yaml. "knowledge" belongs to assistant-service; its
-- tables and the pgvector extension come from that service's Flyway migrations (task A4).
CREATE DATABASE knowledge OWNER mintwise;
