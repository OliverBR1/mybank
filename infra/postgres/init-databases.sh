#!/bin/sh
# Runs only when the data volume is created. One database and one owner per service.
set -eu

create_database() {
  psql -v ON_ERROR_STOP=1 -v name="$1" -v password="$2" --username "$POSTGRES_USER" --dbname postgres <<'SQL'
CREATE ROLE :"name" LOGIN PASSWORD :'password';
CREATE DATABASE :"name" OWNER :"name";
REVOKE CONNECT ON DATABASE :"name" FROM PUBLIC;
SQL
}

create_database users "$USERS_DB_PASSWORD"
create_database accounts "$ACCOUNTS_DB_PASSWORD"
create_database keycloak "$KEYCLOAK_DB_PASSWORD"
