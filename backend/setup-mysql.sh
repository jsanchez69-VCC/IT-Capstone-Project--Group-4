#!/usr/bin/env bash
# One-time MySQL setup: creates the database and DB user, asks for the first admin login,
# and writes everything to mysql.env (git-ignored) for run-mysql.sh.
# Uses "sudo mysql" by default. If root has a password:  MYSQL_ADMIN="mysql -u root -p" bash setup-mysql.sh
# Running it again just resets the DB user's password.
set -euo pipefail
cd "$(dirname "$0")"

MYSQL_ADMIN=${MYSQL_ADMIN:-sudo mysql}
DB_NAME=${DB_NAME:-onboarding_db}
DB_USER=${DB_USER:-onboarding}

ask_password() {  # ask_password "prompt" -> prints the password (8+ chars, no ' or \, typed twice)
  local p1 p2
  while true; do
    read -r -s -p "$1: " p1; echo >&2
    read -r -s -p "  again: " p2; echo >&2
    if [ "$p1" != "$p2" ]; then echo "  They do not match, try again." >&2
    elif [ ${#p1} -lt 8 ]; then echo "  Use at least 8 characters." >&2
    elif [[ "$p1" == *"'"* || "$p1" == *"\\"* ]]; then echo "  Please do not use ' or \\ in the password." >&2
    else printf '%s' "$p1"; return; fi
  done
}

echo "== MySQL database"
echo "Database: $DB_NAME   MySQL user: $DB_USER"
read -r -p "Make up a password for the MySQL user (press Enter to generate one): " -s DB_PASSWORD; echo
if [ -z "$DB_PASSWORD" ]; then
  DB_PASSWORD=$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24)
  echo "  Generated a random password (it is saved in mysql.env)."
elif [ ${#DB_PASSWORD} -lt 8 ] || [[ "$DB_PASSWORD" == *"'"* || "$DB_PASSWORD" == *"\\"* ]]; then
  echo "  Use at least 8 characters and no ' or \\ . Run the script again."; exit 1
fi

echo "Creating the database and user with: $MYSQL_ADMIN  (you may be asked for your password)"
$MYSQL_ADMIN <<SQL
CREATE DATABASE IF NOT EXISTS \`$DB_NAME\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS '$DB_USER'@'localhost' IDENTIFIED BY '$DB_PASSWORD';
CREATE USER IF NOT EXISTS '$DB_USER'@'127.0.0.1' IDENTIFIED BY '$DB_PASSWORD';
ALTER USER '$DB_USER'@'localhost' IDENTIFIED BY '$DB_PASSWORD';
ALTER USER '$DB_USER'@'127.0.0.1' IDENTIFIED BY '$DB_PASSWORD';
GRANT ALL PRIVILEGES ON \`$DB_NAME\`.* TO '$DB_USER'@'localhost';
GRANT ALL PRIVILEGES ON \`$DB_NAME\`.* TO '$DB_USER'@'127.0.0.1';
FLUSH PRIVILEGES;
SQL
echo "  Done."

echo
echo "== First admin account"
read -r -p "Username [admin]: " ADMIN_USER; ADMIN_USER=${ADMIN_USER:-admin}
read -r -p "Email: " ADMIN_EMAIL
ADMIN_PASSWORD=$(ask_password "Password (8+ characters)")

umask 077
cat > mysql.env <<ENV
# Used by run-mysql.sh. Keep this file private.
DB_HOST=localhost
DB_PORT=3306
DB_NAME=$DB_NAME
DB_USER=$DB_USER
DB_PASSWORD='$DB_PASSWORD'

# First admin, only created on the first start. You can delete the password line after that.
APP_BOOTSTRAP_ADMIN_USERNAME=$ADMIN_USER
APP_BOOTSTRAP_ADMIN_EMAIL=$ADMIN_EMAIL
APP_BOOTSTRAP_ADMIN_PASSWORD='$ADMIN_PASSWORD'
ENV
chmod 600 mysql.env
echo
echo "Saved mysql.env. Start the backend with:  bash run-mysql.sh"
