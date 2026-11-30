#!/usr/bin/env bash
# Starts the backend on MySQL using the settings in mysql.env (see setup-mysql.sh).
set -euo pipefail
cd "$(dirname "$0")"

# mysql.env can live here or in ../backend-private (outside the repo)
ENV_FILE=mysql.env
[ -f "$ENV_FILE" ] || ENV_FILE=../backend-private/mysql.env
if [ ! -f "$ENV_FILE" ]; then
  echo "mysql.env not found. Run  bash setup-mysql.sh  first."; exit 1
fi
set -a; . "$ENV_FILE"; set +a

MVN=$(command -v mvn || true)
[ -z "$MVN" ] && [ -x "$HOME/.maven/bin/mvn" ] && MVN="$HOME/.maven/bin/mvn"
[ -z "$MVN" ] && { echo "Maven (mvn) not found."; exit 1; }

exec "$MVN" spring-boot:run -Dspring-boot.run.profiles=mysql
