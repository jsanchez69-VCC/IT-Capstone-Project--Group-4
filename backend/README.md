# Ethos Events Onboarding/Offboarding – Backend

Backend for our capstone project (Group 4): an IT onboarding/offboarding system for Ethos Events.
It handles logins, employee records, onboarding and offboarding checklists, equipment tracking,
help desk tickets and a dashboard.

Built with Java 21, Spring Boot 3.5, Spring Data JPA and Spring Security. It uses H2 for local
development and MySQL for the real deployment.

## Getting started

Run `OnboardingApplication` from VS Code, or:

```bash
mvn spring-boot:run
```

The API runs on `http://localhost:8081`. By default it uses an H2 database stored in `./data`, so data
survives restarts. Delete that folder to start over, or use `--spring.profiles.active=memory` for a database
that is wiped every time. The H2 console is at `/h2-console` (JDBC URL `jdbc:h2:file:./data/onboardingdb`,
user `sa`, no password).

The `data` folder is created wherever you start the app from, so if you switch between VS Code and the
terminal you can end up with two different databases.

### Demo accounts

These are created on startup while `app.seed-demo-data=true`. They're for local testing only.

| Username | Password | Role |
|---|---|---|
| admin | Admin123! | ADMIN |
| it | It123456! | IT |
| hr | Hr123456! | HR |
| employee | Employee123! | EMPLOYEE |

## Running on MySQL

The `mysql` profile switches to MySQL 8, turns off the demo accounts and creates the first admin from
settings you choose.

```bash
bash setup-mysql.sh   # once: creates the database + user and asks for the admin login
bash run-mysql.sh     # starts the backend
```

`setup-mysql.sh` saves the settings to `mysql.env`, which is git-ignored. You can also keep it outside the
project in a `backend-private` folder next to `backend`; `run-mysql.sh` checks both places. It connects with `sudo mysql`; if your
root user has a password, run `MYSQL_ADMIN="mysql -u root -p" bash setup-mysql.sh` instead. After the first
start you can remove the `APP_BOOTSTRAP_ADMIN_PASSWORD` line from `mysql.env`, since the admin only gets
created once.

On Windows or with MySQL Workbench, run `mysql-setup.sql` as root (change `CHANGE_ME` first), then start the
app with `--spring.profiles.active=mysql` and these environment variables:

| Variable | What it is | Default |
|---|---|---|
| `DB_PASSWORD` | MySQL user's password | required |
| `DB_USER` | MySQL user | `onboarding` |
| `DB_HOST`, `DB_PORT`, `DB_NAME` | database location | `localhost`, `3306`, `onboarding_db` |
| `APP_BOOTSTRAP_ADMIN_USERNAME` | first admin's username | none |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | first admin's email | `<username>@example.com` |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | first admin's password (8+ characters) | none, so no admin is created |

In VS Code you can point the launch config's `envFile` at `mysql.env`. Tables are created automatically.

## Project structure

```
src/main/java/com/onboarding/
  model/        JPA entities and enums
  repository/   Spring Data repositories
  service/      business logic
  controller/   REST endpoints
  dto/          request bodies
  config/       security, CORS, error handling, demo data, first-admin setup
src/test/       automated tests
```

## Using the API from the frontend

- Log in with `POST /api/auth/login`. It returns `{ token, id, username, email, role }`.
- Send the token on every other request: `Authorization: Bearer <token>`. Tokens last 8 hours
  (`app.token-hours`) and are stored in the database, so a backend restart doesn't log people out.
- Allowed frontend addresses are set in `app.cors.allowed-origins` in `application.properties`.
  Add yours there if it's missing.
- Errors always come back as `{"error": "message"}`.

| Status | Meaning |
|---|---|
| 400 | Bad or missing input, unknown id |
| 401 | Not logged in, wrong password, or account disabled |
| 403 | Logged in but your role can't do this |
| 409 | Conflict, e.g. issuing equipment that's already issued |
| 500 | Server error (details go to the backend log) |

Lists of employees, processes, equipment, tickets, notifications and users can be paged with
`?page=0&size=20`. Without those parameters you get the whole list. Totals are returned in the
`X-Total-Count` and `X-Total-Pages` headers.

## Endpoints

### Auth
- `POST /api/auth/login` – `{ username, password }`
- `POST /api/auth/register` – `{ username, email, password, role }` (admin only)
- `GET /api/auth/me` – the logged-in user
- `POST /api/auth/logout`
- `PUT /api/auth/password` – `{ currentPassword, newPassword }`. Logs out your other sessions.

### User accounts (admin only)
- `GET /api/users`, `GET /api/users/{id}`
- `POST /api/users/{id}/disable` – blocks login and ends all their sessions. You can't disable yourself
  or the last enabled admin.
- `POST /api/users/{id}/enable`
- `POST /api/users/{id}/reset-password` – `{ newPassword }`

### Employees
- `POST /api/employees` – `{ fullName, email, jobTitle, department, startDate?, status? }`
- `GET /api/employees` – optional `?status=ACTIVE|UPCOMING|INACTIVE` and `?search=`
- `GET /api/employees/{id}`, `PUT /api/employees/{id}`
- `DELETE /api/employees/{id}` – returns 409 if they still have processes, equipment or tickets
- `POST /api/employees/{id}/link-user` – `{ userId }` links a login account (admin only). `DELETE` unlinks it.

Dates use `yyyy-MM-dd`. An employee whose start date is in the future shows as `UPCOMING`.

### Onboarding and offboarding
- `POST /api/processes/start` – `{ employeeId, type, startDate?, endDate?, taskDescriptions? }`
  - `type` is `ONBOARDING` or `OFFBOARDING`
  - leave out `taskDescriptions` to get the default checklist (7 onboarding tasks, 6 offboarding tasks,
    defined in `OnboardingProcessService`)
- `GET /api/processes`, `GET /api/processes/{id}`, `GET /api/processes/employee/{employeeId}`,
  `GET /api/processes/{id}/tasks`
- `PATCH /api/processes/tasks/{taskId}` – `{ status: PENDING | IN_PROGRESS | DONE }`

The process status (`NOT_STARTED`, `IN_PROGRESS`, `COMPLETED`) is worked out from the tasks.
Offboarding also does a few things automatically:
- "Remove system access" set to `DONE` marks the employee's access as removed and disables their login account
- "Collect company equipment" set to `DONE` checks in everything still issued to them
- once every task is done, the employee becomes `INACTIVE`, gets an end date, and their login is disabled
  (this also covers custom checklists)

The last enabled admin account is never disabled automatically. IT gets a notification instead.

### Equipment
- `POST /api/equipment` – `{ type, serialNumber, model?, purchaseDate?, condition?, notes? }`
  (`condition`: `NEW`, `GOOD`, `FAIR` or `DAMAGED`)
- `GET /api/equipment`, `GET /api/equipment/available`, `GET /api/equipment/employee/{employeeId}`
- `POST /api/equipment/issue` – `{ equipmentId, employeeId }`
- `POST /api/equipment/{id}/sign-receipt`
- `POST /api/equipment/{id}/return` – optional `{ condition, notes }`. Returned items go back to `AVAILABLE`,
  or `LOST_OR_DAMAGED` if they come back damaged.
- `PATCH /api/equipment/{id}` – update `condition`, `notes` or `model`
- `GET /api/equipment/{id}/history`, `GET /api/equipment/history/employee/{employeeId}`

### Help desk tickets
- `POST /api/tickets` – `{ title, description?, category?, priority?, employeeId? }`. New tickets go to
  the IT queue. Staff can file a ticket for someone with `employeeId`; employees always file as themselves.
- `GET /api/tickets` – optional `?status=` and `?search=`
- `GET /api/tickets/{id}`, `GET /api/tickets/employee/{employeeId}`
- `PATCH /api/tickets/{id}` – any of `status`, `priority`, `assignedTo`, `queue`
  (statuses: `OPEN`, `IN_PROGRESS`, `PENDING`, `RESOLVED`, `CLOSED`)

### Notifications, activity log and dashboard
- `GET /api/notifications` – optional `?unread=true`. IT and HR see their own team's, admin sees all.
- `PATCH /api/notifications/{id}/read`, `PATCH /api/notifications/read-all`
- `GET /api/activity?limit=50` – recent actions (admin only)
- `GET /api/dashboard/summary` – counts for employees, processes, tasks, equipment and tickets

### Self-service (any logged-in user)
- `GET /api/me/employee`, `/api/me/tickets`, `/api/me/processes`, `/api/me/tasks`, `/api/me/equipment`

The employee record is matched through `link-user` or by email. If nothing matches, these return 400.

## Roles

| | ADMIN | IT | HR | EMPLOYEE |
|---|---|---|---|---|
| Manage user accounts | ✓ | | | |
| View employees | ✓ | ✓ | ✓ | |
| Create / edit employees | ✓ | | ✓ | |
| Delete employees | ✓ | | | |
| Start onboarding / offboarding | ✓ | | ✓ | |
| View processes, update tasks | ✓ | ✓ | ✓ | |
| View equipment and history | ✓ | ✓ | ✓ | |
| Add, issue, return equipment | ✓ | ✓ | | |
| Submit tickets | ✓ | ✓ | ✓ | ✓ |
| View and update tickets | ✓ | ✓ | | |
| Dashboard and notifications | ✓ | ✓ | ✓ | |
| Activity log | ✓ | | | |
| Own data and password | ✓ | ✓ | ✓ | ✓ |

## Testing

```bash
mvn test
```

This runs the unit tests plus `ApiIntegrationTest`, which starts the whole app on an in-memory database and
goes through the API the same way the frontend would.

`api-tests.sh` is a quick curl-based check against a running instance (it needs the demo accounts):

```bash
mvn spring-boot:run -Dspring-boot.run.arguments=--spring.profiles.active=memory
bash api-tests.sh
```

## Known limitations

- The default checklists follow the Phase 2 examples (7 + 6 tasks). The SRS lists 5 + 5, so one of them
  needs updating once the team decides.
- The SRS still lists the roles as Admin, Manager and Employee.
- Reopening an offboarding task makes the employee `ACTIVE` again, but returned equipment and the disabled
  login stay as they are. An admin can re-enable the account.
- No password reset emails. An admin resets the password instead.
- Tickets only go to the IT queue for now.
- Notifications are in-app only.
- Tokens are random strings checked against the database, not JWTs. A token keeps its role until it
  expires or the user logs out.

## Before deploying

1. Use the `mysql` profile. It turns off the demo accounts, the H2 console and SQL logging.
2. Leave `app.security.enforce=true`.
3. If MySQL is on a different server, turn on SSL in the connection URL.
4. Set `app.cors.allowed-origins` to the real frontend address only.
