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

## Tests

```bash
./mvnw test
```

Integration tests start PostgreSQL and Redis with Testcontainers.

## Not included

Frontend, inpatient care, laboratory, radiology, and BPJS.
