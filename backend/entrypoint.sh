#!/bin/sh
set -eu

# Bind the port provided by Vercel's container runtime (defaults to 8080).
export SERVER_PORT="${PORT:-8080}"

# Derive Spring Boot JDBC settings from Neon / Postgres env vars when DB_URL is unset.
# Prefer the unpooled host so Flyway advisory locks and Hibernate prepared statements work reliably.
if [ -z "${DB_URL:-}" ]; then
  DB_HOST_RESOLVED="${PGHOST_UNPOOLED:-${PGHOST:-}}"
  if [ -n "$DB_HOST_RESOLVED" ] && [ -n "${PGDATABASE:-}" ]; then
    export DB_URL="jdbc:postgresql://${DB_HOST_RESOLVED}:5432/${PGDATABASE}?sslmode=require"
  elif [ -n "${DATABASE_URL_UNPOOLED:-}" ] || [ -n "${DATABASE_URL:-}" ]; then
    RAW_URL="${DATABASE_URL_UNPOOLED:-$DATABASE_URL}"
    NO_SCHEME="${RAW_URL#postgresql://}"
    NO_SCHEME="${NO_SCHEME#postgres://}"
    USERINFO="${NO_SCHEME%%@*}"
    HOST_AND_PATH="${NO_SCHEME#*@}"
    HOST_PORT="${HOST_AND_PATH%%/*}"
    DB_PATH_QUERY="${HOST_AND_PATH#*/}"
    DB_NAME="${DB_PATH_QUERY%%\?*}"
    case "$HOST_PORT" in
      *:*) ;;
      *) HOST_PORT="${HOST_PORT}:5432" ;;
    esac
    export DB_URL="jdbc:postgresql://${HOST_PORT}/${DB_NAME}?sslmode=require"
    if [ -z "${DB_USERNAME:-}" ]; then
      export DB_USERNAME="${USERINFO%%:*}"
    fi
    if [ -z "${DB_PASSWORD:-}" ]; then
      export DB_PASSWORD="${USERINFO#*:}"
    fi
  fi
fi

export DB_USERNAME="${DB_USERNAME:-${PGUSER:-${POSTGRES_USER:-fintrack}}}"
export DB_PASSWORD="${DB_PASSWORD:-${PGPASSWORD:-${POSTGRES_PASSWORD:-}}}"

# Keep HikariCP connections bounded for serverless container scaling.
export SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE="${SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE:-5}"
export SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE="${SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE:-1}"
export MANAGEMENT_HEALTH_MAIL_ENABLED="${MANAGEMENT_HEALTH_MAIL_ENABLED:-${MAIL_ENABLED:-false}}"

# Use writable /tmp storage for ephemeral receipt uploads in serverless containers.
export UPLOAD_RECEIPTS_DIR="${UPLOAD_RECEIPTS_DIR:-/tmp/uploads/receipts}"
mkdir -p "$UPLOAD_RECEIPTS_DIR"

exec java \
  -XX:MaxRAMPercentage=70.0 \
  -XX:+UseG1GC \
  -XX:+ExitOnOutOfMemoryError \
  -Djava.security.egd=file:/dev/./urandom \
  -Duser.timezone=UTC \
  -jar /app/app.jar
