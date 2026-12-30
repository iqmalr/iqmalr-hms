# SATUSEHAT mock

WireMock stubs that imitate the SATUSEHAT staging API. Started by `docker compose up satusehat-mock`
on `http://localhost:8089`.

| Real endpoint | Mock |
|---|---|
| `POST /oauth2/v1/accesstoken?grant_type=client_credentials` | any client ID and secret; `expires_in` is the string `"3599"` |
| `GET /fhir-r4/v1/Patient?identifier=https://fhir.kemkes.go.id/id/nik\|{nik}` | a random IHS number; NIK `0000000000000000` is not found |
| `POST /fhir-r4/v1/Encounter`, `POST /fhir-r4/v1/Condition` | `201` with a new `id`; `400` `OperationOutcome` when a mandatory element is missing |
| `POST /fhir-r4/v1/MedicationRequest`, `POST /fhir-r4/v1/MedicationDispense` | `201` when the contained `Medication` has an `identifier` and a `MedicationType` with system `http://terminology.kemkes.go.id/CodeSystem/medication-type`, and the quantity has `system` and `code`. `NC` needs `Medication.code`; `SD` and `EP` need ingredients whose `strength.numerator` and `strength.denominator` have `system` and `code` |
| `POST /ssrme/v2/ntl/shl` | `403` `CONSENT_REQUIRED` until someone opens the `verificationUrl` from `chl` (`GET /consent`), then `200` with `shlinkUrl`. `practitioner_id` `10000000001` is refused as a role that is not eligible, `10000000002` for an invalid SIP. Consent is one switch for the whole mock; `POST /__admin/scenarios/reset` withdraws it |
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

# BPJS VClaim mock

Served by the same WireMock on `http://localhost:8089/vclaim-rest`, which is the application default (`BPJS_BASE_URL`).

| Endpoint | Behaviour |
|---|---|
| `GET /Peserta/nik/{nik}/tglSEP/{yyyy-MM-dd}` | active participant; NIK of all zeros is not found, all nines is inactive |
| `GET /Peserta/nokartu/{13 digits}/tglSEP/{yyyy-MM-dd}` | active participant |
| `POST /SEP/2.0/insert` | returns a new `noSep` |
| `DELETE /SEP/2.0/delete` | echoes the deleted `noSep` |

Every call needs the headers `X-cons-id`, `X-timestamp`, `X-signature` and `user_key`; their values are not checked.

```sh
curl -H 'X-cons-id: 1' -H 'X-timestamp: 1' -H 'X-signature: x' -H 'user_key: x' \
  localhost:8089/vclaim-rest/Peserta/nik/9271060312000001/tglSEP/2026-12-24
```

Differences from the real service:

- Real responses carry `response` as an AES-256 encrypted, LZ-string compressed string. The mock returns plain JSON.
- Real `X-signature` is HMAC-SHA256 and is verified.
- Response fields are a subset and have not been verified against the official catalog.
