# Practicing SATUSEHAT integration

## Links

- [SATUSEHAT Platform](https://satusehat.kemkes.go.id/platform): register and get your staging credentials.
- [Documentation](https://satusehat.kemkes.go.id/platform/docs/id/playbook/)
- [Dummy patients](https://satusehat.kemkes.go.id/platform/docs/id/fhir/resources/patient/) and [dummy practitioners](https://satusehat.kemkes.go.id/platform/docs/id/fhir/resources/practitioner/)
- Staging API base: `https://api-satusehat-stg.dto.kemkes.go.id`

## Mock or staging

| `.env` | Target |
|---|---|
| `CLIENT_ID` and `CLIENT_SECRET` empty | WireMock mock |
| Both filled in | SATUSEHAT staging sandbox |

`SATUSEHAT_AUTH_URL`, `SATUSEHAT_BASE_URL` and `SATUSEHAT_RME_BASE_URL` override this. The application logs the endpoint at startup.

The demo data is created once, on an empty database. After changing from mock to staging, start again with `docker compose down -v`, which deletes all local data.

## One visit

Start with `DEMO_DATA=true` and `SWAGGER_ENABLED=true`, then open `http://localhost:8081/swagger-ui.html`. Log in as `demo` with your `ADMIN_PASSWORD`.

1. `POST /api/v1/encounters` with the demo patient and today's schedule.
2. `POST .../check-in`, then `.../call`.
3. `POST .../vital-signs`.
4. `PUT .../note` with a diagnosis and a procedure.
5. `PUT .../prescription`.
6. `POST .../note/sign`.
7. `POST .../prescription/dispense`.
8. `GET .../invoice`, then `POST /api/v1/invoices/{id}/payments` for the full amount.

The encounter becomes `COMPLETED` and one outbox event is written. Follow it with `GET /api/v1/outbox-events`: `SENT` means done, `lastError` explains a failure, and `POST /api/v1/outbox-events/{id}/retry` queues it again.

## API

Import [openapi.json](openapi.json) into Postman to get all endpoints of this application.

## Code

| Topic | File |
|---|---|
| Token, requests, errors | `src/main/java/org/iqmalr/hms/client/SatusehatClient.java` |
| Sending order and FHIR payloads | `src/main/java/org/iqmalr/hms/scheduler/OutboxWorker.java` |
| Mock responses | `wiremock/mappings/satusehat.json` |
| Mock fault scenarios | `wiremock/README.md` |

## Before using staging

- Resources in the sandbox cannot be deleted.
- Use only the dummy patients and practitioners from the official SATUSEHAT documentation.
- The application does not create a `Location`. Register one in your organization and put its id in `SATUSEHAT_LOCATION_ID`.
- The demo practitioner may need a `PractitionerRole` in your organization. This has not been verified for a new organization.
- Compounded medicines have only been tested against the mock.

## Where staging differs from the mock

- `Observation.issued` is required.
- The contained `Medication` needs an `identifier`.
- The `MedicationType` system must use `http://`, although the documentation shows `https://`.
- Medication quantities need `system` and `code`.
- Error messages vary, so do not match on their text.
