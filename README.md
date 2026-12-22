# Loan Application Backend

Java 21 / Spring Boot backend for customer loan applications and banker underwriting. PostgreSQL stores application and workflow data; JWTs protect authenticated API routes.

## Requirements

- JDK 21
- PostgreSQL
- Docker, for the Testcontainers-backed full application context test

## Local configuration

Create a PostgreSQL database named `loan_portal_db`, then configure the connection and signing secret in the process environment. Do not commit credentials or production JWT secrets.

```bash
export DB_URL='jdbc:postgresql://localhost:5432/loan_portal_db'
export DB_USERNAME='postgres'
export DB_PASSWORD='your-local-database-password'
export JWT_SECRET="$(openssl rand -base64 32)"
```

`JWT_SECRET` must contain at least 256 bits of key material. Existing tokens become invalid when the signing secret changes. Optional settings are `JWT_EXPIRATION_MS` (defaults to `86400000`), `DB_URL` (defaults to the local URL above), and `DB_USERNAME` (defaults to `postgres`).

Run the API from the project root:

```bash
./gradlew bootRun
```

The API listens on `http://localhost:8080`. Public registration creates customer accounts only; banker accounts must be provisioned through a trusted administrative process. Loan documents are accessible to their customer and the assigned banker; bankers can also access unassigned applications.

## Workflow

Applications start as `SUBMITTED`. Bankers can move a submission to `UNDER_REVIEW`, request documents with `DOCS_REQUIRED`, or reject it. A customer resubmission returns the application to `UNDER_REVIEW`; bankers can then request more documents, approve, or reject it. `APPROVED` and `REJECTED` are terminal states.

`POST /api/loans/{loanId}/resubmit-documents` accepts the uploaded `files` plus an optional `remarks` form field (maximum 1000 characters). The customer UI requires remarks before enabling submit; the backend trims them and stores them as the audit log `remarks` so bankers see the customer's note in the audit trail.

`POST /api/loans/{id}/remarks` lets an authenticated customer add a remark to their own active application (`SUBMITTED` or `UNDER_REVIEW`). The remark is saved to the audit trail and triggers a banker notification when a banker is assigned.

## Tests and coverage

Run the backend test suite with:

```bash
./gradlew test
```

Run tests plus the JaCoCo coverage threshold check with:

```bash
./gradlew check
```

`check` fails if line or branch coverage falls below 80%. Reports are written to `build/reports/jacoco/test/` (HTML and XML).

Most controller and service tests use mocks. `LoanApplicationBackendApplicationTests` starts PostgreSQL through Testcontainers and requires Docker to be available.
