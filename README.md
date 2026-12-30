# Folio document workspace

A small document management application built with Spring Boot, Spring Security, JWT, PostgreSQL, and a responsive browser interface. This repository is the local baseline for the ENSET application-security project. The separate [corrected version](fixed-version/README.md) runs on port `8081` with its own database.

## Run locally

Requirements: Java 17+, Maven, and PostgreSQL. Docker Compose can start the database:

```sh
docker compose up -d db
mvn spring-boot:run
```

Open <http://127.0.0.1:8080/>. The database uses host port `55432`. For an existing PostgreSQL installation, create a `security_lab` database and set `DB_URL`, `DB_USER`, and `DB_PASSWORD` before running Maven.

Demo accounts use fictitious data:

| Username | Password | Role |
| --- | --- | --- |
| `alice` | `alice123` | USER |
| `bob` | `bob123` | USER |
| `admin` | `admin123` | ADMIN |

The browser app supports registration, sign in, document creation, search, detail views, editing, deletion, and copied document links. Administrators see all documents and a people directory. The REST contract is at <http://127.0.0.1:8080/v3/api-docs> and Swagger UI at <http://127.0.0.1:8080/swagger-ui.html>.

The application is intentionally used for authorized security testing. Keep it on localhost with fictitious data. The JWT signing key is generated at startup, so existing tokens stop working after a restart. New registrations receive the USER role.

## Project work

- [Audit walkthrough](docs/audit-walkthrough.md) records five reproducible scenarios and the expected baseline behavior.
- `bash scripts/live-smoke.sh` checks the API against a running local instance.
- `mvn test` runs integration tests with an in-memory database.

The five corresponding fixes live in [fixed-version](fixed-version/README.md). Use the two independent applications for the before and after screenshots described in the local reports.
