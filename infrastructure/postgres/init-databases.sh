#!/bin/bash
set -e

create_db() {
  local db="$1" user="$2" pass="$3"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<-SQL
    CREATE USER ${user} WITH PASSWORD '${pass}';
    CREATE DATABASE ${db} OWNER ${user};
    REVOKE ALL ON DATABASE ${db} FROM PUBLIC;
SQL
}

create_db auth_db        auth_user        "$AUTH_DB_PASSWORD"
create_db patient_db     patient_user     "$PATIENT_DB_PASSWORD"
create_db medecin_db     medecin_user     "$MEDECIN_DB_PASSWORD"
create_db calendrier_db  calendrier_user  "$CALENDRIER_DB_PASSWORD"
create_db rendezvous_db  rendezvous_user  "$RENDEZVOUS_DB_PASSWORD"

# Needed later for the no-overlap constraint on slots
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname calendrier_db \
  -c "CREATE EXTENSION IF NOT EXISTS btree_gist;"