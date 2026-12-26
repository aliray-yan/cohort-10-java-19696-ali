# Contact Management System

Keep every contact, email address and phone number in one place. People register with an email address or a phone number, sign in, and manage their own address book: add, edit, search, view and delete contacts, each with labelled email addresses and phone numbers.

> **Stage 3 of 8: User authentication and authorization (API).** This repository is delivered in reviewable increments. Every stage is a complete, working snapshot that builds on the previous one; the checklist below shows what is already implemented and what comes next.

## Requirements checklist

| # | Requirement | Status |
|---|---|---|
| 1 | Project setup: Java, Spring Boot, SQL Server, Git | Done (stage 1) |
| 2 | Application logging with SLF4J / Logback (requests, errors, user activity) | Done (stage 1) |
| 3 | JPA and SQL database schema for users, contacts and related data | Done (stage 2) |
| 4 | Global exception handling, logged with SLF4J | Done (stage 2) |
| 5 | Authentication and authorization: self-registration with email or phone, login, change password | Done (stage 3) |
| 6 | Contacts API: paginated list, search / filter, create, update, delete, detail view | Planned (stage 4) |
| 7 | Unit tests with JUnit and Mockito for controllers, services and data access (every stage ships with its tests) | In progress: every stage ships with its tests |
| 8 | React.js UI: login and registration screens, profile screen with change password and logout | Planned (stage 5) |
| 9 | React.js UI: contact management screen (paginated list, search, create / update / delete modals, details) | Planned (stage 6) |
| 10 | Optional: export contacts to a file and import them from a file | Planned (stage 7) |
| 11 | SonarQube integration with rules for Java and JavaScript | Planned (stage 8) |
| 12 | Git version control with a branching and merging strategy | Done (stage 1) |

## Tech stack

| Area | Technology |
|---|---|
| Backend | Java 17, Spring Boot 3.5, Spring MVC (REST), Bean Validation |
| Persistence | Spring Data JPA, Hibernate, SQL Server 2022 (H2 in memory for tests) |
| Security | Spring Security (stateless), JWT (jjwt), BCrypt |
| Logging | SLF4J with Logback: console, rolling files and an audit log |
| Testing | JUnit 5, Mockito, Spring Boot Test / MockMvc, AssertJ |
| Tooling | Maven, npm, Docker Compose, Git |

## Getting started

### Prerequisites

- JDK 17 or 21 and Maven 3.9+ (newer JDKs may not yet be supported by the test tooling)
- Docker Desktop, for SQL Server (or your own SQL Server instance)

### 1. Database

Set a strong `DB_PASSWORD` in your terminal before starting Compose and Spring Boot. In PowerShell, use `$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "Local SQL Server password" -AsSecureString)).Password`. Run both commands from that terminal, or set the same variable in each terminal.

Set a unique JWT signing secret of at least 32 characters in the same terminal:

```bash
# Bash / Git Bash
export JWT_SECRET="$(openssl rand -base64 48)"
export DB_PASSWORD="YourStrong!Passw0rd"
```

```powershell
# PowerShell (Windows PowerShell 5.1 and PowerShell 7)
$bytes = New-Object byte[] 48
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes); $rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "Local SQL Server password" -AsSecureString)).Password
```

```bash
docker compose up -d sqlserver
docker compose run --rm db-init
```

The second command waits for SQL Server and creates the empty `contactsdb` database. Start the backend after it prints `Database contactsdb is ready` and exits successfully. If it exits with an error, check `docker compose logs sqlserver` and rerun the second command. Hibernate creates the mapped tables when the backend starts.

Without Docker: install SQL Server, run `database/init-database.sql` (SSMS / Azure Data Studio) and point the API at it with `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` (see [Configuration](#configuration)). On Apple Silicon the SQL Server image needs Docker Desktop's x86/amd64 emulation (Rosetta).

**Upgrading an existing database** (created by an earlier stage or by `database/schema.sql`): back it up, check that `DB_URL` points at it, then start the backend as usual. Flyway finds tables without a migration history, records a baseline at version `0` and applies every migration from `V1` on: existing accounts get a security key, and stored phone numbers are rewritten without spaces, dashes and brackets. Accounts whose numbers would become identical are left unchanged; correct them by hand before opening registration to users, so that nobody else can register the number first. An empty database needs no baseline.

### 2. Backend

```bash
cd backend
mvn spring-boot:run
```

The API listens on <http://localhost:8080>.

Try it with Bash / Git Bash:

```bash
# create an account - the response contains a JWT
curl -X POST http://localhost:8080/api/auth/register -H "Content-Type: application/json" \
  -d '{"firstName":"Ali","lastName":"Khan","email":"ali@example.com","password":"Passw0rd!"}'

# use the token
curl http://localhost:8080/api/users/me -H "Authorization: Bearer <token>"
```

or with PowerShell:

```powershell
$body = @{ firstName = "Ali"; lastName = "Khan"; email = "ali@example.com"; password = "Passw0rd!" } | ConvertTo-Json
$auth = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/auth/register -ContentType "application/json" -Body $body
Invoke-RestMethod -Uri http://localhost:8080/api/users/me -Headers @{ Authorization = "Bearer $($auth.token)" }
```

## Configuration

Backend settings live in `backend/src/main/resources/application.yml`; each one can be overridden with an environment variable.

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:sqlserver://localhost:1433;databaseName=contactsdb;encrypt=true;trustServerCertificate=true` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `sa` / required environment variable | database login (docker-compose reads `DB_PASSWORD` from `.env`) |
| `JPA_DDL_AUTO` | `update` | `update` lets Hibernate create the tables; use `none` if you run `database/schema.sql` yourself |
| `LOG_DIR` / `APP_LOG_LEVEL` | `logs` / `INFO` | folder of the log files / level of `com.contactmanager` |
| `SERVER_PORT` | `8080` | HTTP port of the API |
| `JWT_SECRET` | required; no default | unique HMAC secret for signing tokens, **at least 32 characters** |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | browser origins allowed to call the API |

## API

All endpoints are under `/api`. Everything except `/api/auth/**`, `OPTIONS` preflight requests, and `/actuator/health` needs the header `Authorization: Bearer <token>`.

| Method | Path | Description |
|---|---|---|
| POST | `/api/auth/register` | register with `firstName`, `lastName`, `password` and an `email` and/or `phone`; returns `201` with `{ token, tokenType, expiresIn, user }` |
| POST | `/api/auth/login` | `{ identifier, password }` where `identifier` is the email or phone used at registration; returns the same body |
| GET | `/api/users/me` | the signed-in user's profile |
| PUT | `/api/users/me/password` | `{ currentPassword, newPassword }`; `204` on success |
| GET | `/actuator/health` | liveness / database health (public) |

## Error format

Every failing request returns the same JSON body, and every error is logged:

```json
{
  "timestamp": "2026-03-14T09:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/contacts",
  "fieldErrors": { "firstName": "First name is required", "emails[0].address": "Email address is not valid" }
}
```

`fieldErrors` only appears for validation errors. Status codes:

| Status | Meaning |
|---|---|
| 400 | validation errors, malformed JSON, bad parameters, business rule violations |
| 401 | missing, invalid or expired token; wrong email / phone number or password |
| 403 | authenticated but not allowed |
| 404 | not found (a contact of another user is reported as not found, too) |
| 405 / 415 | wrong HTTP method / content type |
| 409 | duplicate email or phone number, or another database constraint |
| 413 | upload larger than 2 MB |
| 500 | unexpected error: generic message for the client, full stack trace in the log |

## Database

Tables (created by Hibernate with `JPA_DDL_AUTO=update`, or by hand with `database/schema.sql`):

| Table | Columns |
|---|---|
| `users` | `id`, `first_name`, `last_name`, `email` (optional, unique), `phone` (optional, unique), `password_hash` (BCrypt), `created_at` |
| `contacts` | `id`, `owner_id` (to `users`), `first_name`, `last_name`, `title`, `created_at`, `updated_at`; index on `(owner_id, last_name, first_name)` |
| `contact_emails` | `id`, `contact_id` (to `contacts`), `label`, `address` |
| `contact_phones` | `id`, `contact_id` (to `contacts`), `label`, `phone_number` |

Design notes:

- A user registers with an email **or** a phone number, so both columns are nullable. SQL Server treats NULLs as equal in a plain `UNIQUE` constraint (only one row could have no email), so uniqueness uses *filtered* unique indexes (`WHERE email IS NOT NULL`). Hibernate's SQL Server dialect generates the same.
- Names and titles are `NVARCHAR`, so Urdu, Arabic, Chinese and other scripts are stored correctly.
- Every contact belongs to one user (`owner_id`) and every query is scoped by it. Deleting a user cascades to their contacts and contact details; deleting a contact cascades to its emails and phone numbers. Both Hibernate-generated and manual schemas enforce these foreign-key cascades.
- Collections are lazy and batch-fetched (`default_batch_fetch_size`) so listing a page of contacts does not trigger one query per contact; `open-in-view` is off.
- Flyway runs the scripts in `backend/src/main/resources/db/migration` before Hibernate starts. They upgrade existing tables and do nothing on an empty database.
- To own the schema, run `database/schema.sql` and start the API with `JPA_DDL_AUTO=none`. Flyway still runs at startup and needs permission to change the schema. If the login used by the API must not have it, also set `SPRING_FLYWAY_ENABLED=false` and run the scripts in `backend/src/main/resources/db/migration` yourself, in version order, after `schema.sql` and after every update.

## Logging

SLF4J API with Logback (`backend/src/main/resources/logback-spring.xml`).

| Output | Content |
|---|---|
| console | everything at INFO and above |
| `logs/contact-management-system.log` | everything; rolled daily and at 10 MB, 14 days kept |
| `logs/error.log` | ERROR level only |
| `logs/audit.log` | user activity (`event=...` lines: registrations, logins, password changes) |

Application requests carry a request ID in the logs and in the `X-Request-Id` response header. The filter skips paths starting with `/actuator`, so those responses omit the header. Startup logs use `req=none`, and logs without an authenticated user use `user=anonymous`.
The exception handler logs client errors as warnings and unexpected errors at ERROR with a stack trace. Authentication audit events use user IDs; failed logins use a masked identifier.
Passwords, tokens and full email addresses / phone numbers are never logged, and user-supplied text is sanitised before it is logged.
Change the folder with `LOG_DIR` and the level with `APP_LOG_LEVEL`.

## Tests

```bash
cd backend && mvn test            # uses an in-memory H2 database: no SQL Server needed
```

- **Context**: the whole Spring context starts (smoke test)
- **Persistence**: `@DataJpaTest` on H2: search (case, wildcards, owner scoping), pagination, ordering, cascade delete, unique email
- **Errors**: global exception handler (status codes, JSON shape, no leaked details)
- **Authentication**: `JwtService`, `AuthService`, `UserService` with Mockito; auth controllers with MockMvc; end-to-end sign-up / login / password change through the real security filter chain

## Git workflow

| Branch | Purpose |
|---|---|
| `main` | current submission and integration branch; stage PRs target `main` as directed by the mentor |
| `develop` | earlier integration branch; Stage 1 was merged here before the mentor directed later PRs to `main` |
| `feature/<short-name>` | one branch per stage, created from the latest `main` |
| `hotfix/<short-name>` | urgent fix created from `main` |

1. `git checkout main && git pull`, then `git checkout -b feature/<short-name>`.
2. Commit small, working steps with [Conventional Commits](https://www.conventionalcommits.org/) messages (`feat:`, `fix:`, `test:`, `docs:`, `refactor:`, `chore:`).
3. Push the branch and open a pull request into `main`; the pull-request template is the review checklist.
4. Ask the mentor to review and merge the PR, then create the next stage branch from the updated `main`.

## Security notes

- Passwords are hashed with BCrypt; the policy is 8-72 characters with at least one letter and one digit.
- The API is stateless: it issues HMAC-signed JWTs (2 hours) that the client sends as `Authorization: Bearer`. Because no cookies are used, CSRF protection is switched off. **Set `JWT_SECRET` to a long random value in any real deployment.**
- Login failures give the same message for an unknown account and a wrong password, and are logged with a masked identifier.
- Not included (production hardening): rate limiting / lockout, token refresh and revocation, HTTPS termination, email / phone verification and password reset.

## Project structure

```text
contact-management-system/
  backend/                              Spring Boot REST API (Maven)
    src/main/java/com/contactmanager/
      config/                           request logging, security configuration
      controller/                       REST controllers
      dto/                              request / response records
      entity/                           JPA entities
      exception/                        domain exceptions, global exception handler
      repository/                       Spring Data JPA repositories
      security/                         JWT, authentication filter, user details
      service/                          business logic
      util/                             helpers
    src/main/resources/                 application.yml, logback-spring.xml
    src/test/java/com/contactmanager/   unit, slice and end-to-end tests (H2 in memory)
  database/                             SQL Server scripts
  docker-compose.yml                    SQL Server
  .github/pull_request_template.md      pull-request checklist
```

## Troubleshooting

- **`Login failed for user 'sa'`**: SQL Server keeps the password it was first started with, so make sure `DB_PASSWORD` matches that original password. `docker compose down` stops the containers without deleting the database volume. Do not use `docker compose down -v` to reset credentials unless you have a verified backup and intentionally accept deleting all data in that volume.
- **`Cannot open database "contactsdb"`**: run `docker compose up -d` (the `db-init` container creates it) or `database/init-database.sql`.
- **A port is already in use** (1433, 8080): stop the other process or change the port (`SERVER_PORT` for the API).
- **Mockito / Byte Buddy errors on very new JDKs**: build with JDK 17 or 21.
