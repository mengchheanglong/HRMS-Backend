#!/bin/sh
# Creates the application's database user. It owns nothing; Flyway grants its rights.
set -e
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v app_user="$APP_DB_USERNAME" -v app_password="$APP_DB_PASSWORD" <<'SQL'
create user :"app_user" with password :'app_password';
SQL
