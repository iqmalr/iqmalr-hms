# iqmalr-hms

Backend for an Indonesian outpatient clinic: registration, queue, consultation (EMR), prescription, pharmacy, cashier, and reporting to SATUSEHAT, the national health data platform.

Stack: Java 27, Spring Boot 4.2, PostgreSQL 17, Redis 7, Flyway, Testcontainers, WireMock.

## Flow

```mermaid
flowchart LR
    A[Register] --> B[Queue] --> C[Consult] --> D[Prescribe] --> E[Pharmacy] --> F[Cashier]
    F --> G[(Outbox)] --> H[SATUSEHAT]
```

## Highlights

- **Idempotent outbox.** A completed encounter writes one outbox row in the same transaction. A worker claims rows with `FOR UPDATE SKIP LOCKED` and a lease, stores each returned SATUSEHAT id, and skips finished steps on retry. Failures back off exponentially and end in `DEAD`, which an admin can requeue.
- **Multi-facility tenancy.** The JWT carries the active facility, and a Hibernate filter scopes JPA reads to it.
- **Concurrency safety.** Tests run parallel requests against real PostgreSQL for queue numbers, stock dispensing, payments, and medical record numbers.
- **Sensitive data.** NIK and SATUSEHAT client secrets are encrypted at rest, changes are audit logged, and clinical records are soft deleted.

## SATUSEHAT integration

| Feature | Status |
|---|---|
| OAuth token per facility, cached in Redis | Built |
| Patient IHS number lookup by NIK | Built |
| `Encounter`, `Condition`, vital sign `Observation`, ICD-9-CM coded `Procedure`, SNOMED coded `AllergyIntolerance`, and non-compounded `MedicationRequest` and `MedicationDispense` submission | Built, tested against the WireMock mock |
| National EMR consent link (`chl`) | Built, verified on the staging sandbox |
| National EMR access (`shl`) | Not built: the sandbox rejects the test practitioner's license (SIP) |
| Compounded medicines divided into equal parts | Built, tested against the WireMock mock |
| Compounded medicines with a dose per portion (d.t.d) | Not built |

## Run locally

Requires JDK 27 and Docker.

```bash
cp .env.example .env
```

In `.env`, set `DATABASE_PASSWORD`, `REDIS_PASSWORD`, `JWT_SECRET`, and `DATA_ENCRYPTION_KEY`. Then start the whole stack:

```bash
docker compose up --build
```

The API listens on port 8081 and talks to the SATUSEHAT mock, with sample data when `DEMO_DATA=true`. See [satusehat-integration/README.md](satusehat-integration/README.md). Set `SWAGGER_ENABLED=true` to open Swagger UI at `http://localhost:8081/swagger-ui.html`. The first admin account comes from `ADMIN_USERNAME` and `ADMIN_PASSWORD`.

Mock fault scenarios are described in [wiremock/README.md](wiremock/README.md).

### Without Docker

Requires JDK 27, PostgreSQL 17, Redis 7 with a password (`requirepass`), and `curl`. The commands are for bash or zsh.

1. Create the database: `psql -U postgres -c "CREATE DATABASE iqmalr_hms_db"`.
2. Run `cp .env.example .env`. Set `DATABASE_PASSWORD`, `REDIS_PASSWORD`, `JWT_SECRET`, and `DATA_ENCRYPTION_KEY` (none may stay empty), set `SWAGGER_ENABLED=true`, and add your local ports:

   ```
   DB_PORT=5432
   REDIS_PORT=6379
   ```

3. Start the SATUSEHAT mock in its own terminal, from the repository root:

   ```bash
   curl -L -o /tmp/wiremock.jar https://repo1.maven.org/maven2/org/wiremock/wiremock-standalone/3.9.1/wiremock-standalone-3.9.1.jar
   java -jar /tmp/wiremock.jar --port 8089 --root-dir wiremock --global-response-templating
   ```

4. Load `.env` and start the application, which does not read the file by itself:

   ```bash
   set -a; . ./.env; set +a
   ./mvnw spring-boot:run
   ```

The API listens on port 8080, so Swagger UI is at `http://localhost:8080/swagger-ui.html`.

## Postman

1. Import [satusehat-integration/openapi.json](satusehat-integration/openapi.json).
2. Set the base URL to `http://localhost:8081` (Docker) or `http://localhost:8080` (without Docker).
3. Send `POST /api/v1/auth/login` with your username and password, for example `{"username": "demo", "password": "<ADMIN_PASSWORD>"}`.
4. Copy `data.accessToken` from the response into the collection's Authorization tab as a Bearer Token.

The file describes release `v1.0.0-clinic`; newer endpoints are only listed in Swagger UI.

## Tests

```bash
./mvnw test
```

Integration tests start PostgreSQL and Redis with Testcontainers.

## Not included

Frontend, inpatient care, laboratory, radiology, and BPJS.
