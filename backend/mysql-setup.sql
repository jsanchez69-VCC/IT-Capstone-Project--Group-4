-- Same as setup-mysql.sh, for Workbench or Windows. Run as root.
-- Replace CHANGE_ME with a real password first (and don't commit it).
CREATE DATABASE IF NOT EXISTS onboarding_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'onboarding'@'localhost' IDENTIFIED BY 'CHANGE_ME';
CREATE USER IF NOT EXISTS 'onboarding'@'127.0.0.1' IDENTIFIED BY 'CHANGE_ME';
GRANT ALL PRIVILEGES ON onboarding_db.* TO 'onboarding'@'localhost';
GRANT ALL PRIVILEGES ON onboarding_db.* TO 'onboarding'@'127.0.0.1';
FLUSH PRIVILEGES;
-- Then start the app with --spring.profiles.active=mysql and set DB_PASSWORD plus the
-- APP_BOOTSTRAP_ADMIN_* variables (see the README).
