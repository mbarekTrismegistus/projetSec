# Folio — corrected version

This directory is a separate runnable copy of Folio with the five documented security fixes. The project root remains the vulnerable baseline. The two versions use separate ports and PostgreSQL volumes, so they can run side by side.

## Run

Requirements: Java 17+, Maven, and Docker Compose.

```sh
cd fixed-version
docker compose up -d --wait db
mvn spring-boot:run
```

Open <http://127.0.0.1:8081/>. The corrected database listens only on `127.0.0.1:55433`. The baseline stays at <http://127.0.0.1:8080/> with its database on port `55432`.

Demo accounts are `alice/alice123` and `bob/bob123` (USER), and `admin/admin123` (ADMIN). The fixed app allows owners and Admin to access a document, restricts both admin data APIs to Admin, parameterizes search, renders document text safely, and blocks a username for one minute after five failed sign-in attempts within five minutes.

For before and after screenshots, use the same accounts and payloads in [the audit report](../reports/security-audit/main.tex). The browser page URLs remain public SPA routes; the data APIs enforce the permissions. A USER opening an admin page directly sees an access error after the API returns HTTP 403.
