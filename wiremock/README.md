# SATUSEHAT mock

WireMock stubs that imitate the SATUSEHAT staging API. Started by `docker compose up satusehat-mock`
on `http://localhost:8089`.

| Real endpoint | Mock |
|---|---|
| `POST /oauth2/v1/accesstoken?grant_type=client_credentials` | any client ID and secret; `expires_in` is the string `"3599"` |
| `GET /fhir-r4/v1/Patient?identifier=https://fhir.kemkes.go.id/id/nik\|{nik}` | a random IHS number; NIK `0000000000000000` is not found |
| `POST /fhir-r4/v1/Encounter`, `POST /fhir-r4/v1/Condition` | `201` with a new `id`; `400` `OperationOutcome` when a mandatory element is missing |
| `PUT /fhir-r4/v1/Encounter/{id}` | `200`; needs `id`, `diagnosis`, `period.end` |
| any FHIR call without `Authorization` | `401` Apigee fault body |

## Switching faults

Faults apply to every `/fhir-r4/v1/**` call until reset.

```sh
curl -X PUT localhost:8089/__admin/scenarios/fault/state -d '{"state":"500"}'
curl -X PUT localhost:8089/__admin/scenarios/fault/state -d '{"state":"429"}'
curl -X PUT localhost:8089/__admin/scenarios/fault/state -d '{"state":"timeout"}'
curl -X PUT localhost:8089/__admin/scenarios/fault/state -d '{"state":"expired-token"}'
curl -X POST localhost:8089/__admin/scenarios/reset
```

`expired-token` answers `401` once and then recovers by itself. For a plain delay on every response:

```sh
curl -X POST localhost:8089/__admin/settings -d '{"fixedDelay":3000}'
```
