package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.ConsentLinkService;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.CryptoService;
import org.iqmalr.hms.client.SatusehatClient;
import org.iqmalr.hms.exception.SatusehatException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.client.SatusehatClient.ConsentLink;
import org.iqmalr.hms.client.SatusehatClient.Credentials;
import org.iqmalr.hms.client.SatusehatClient.NationalEmrLink;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConsentLinkServiceImpl implements ConsentLinkService {
    private final EncounterService encounters;
    private final SatusehatClient client;
    private final CryptoService crypto;
    private final AuditService audit;
    private final JdbcTemplate jdbc;

    @Override
    public ConsentLink create(UUID encounterId) {
        return request(encounterId, AuditService.CREATE, "ConsentLink", client::createConsentLink);
    }

    @Override
    public NationalEmrLink openNationalEmr(UUID encounterId) {
        return request(encounterId, AuditService.READ, "NationalEmr", client::openNationalEmr);
    }

    private <T> T request(UUID encounterId, String auditAction, String auditType,
                          BiFunction<Credentials, Map<String, Object>, T> call) {
        Encounter encounter = encounters.get(encounterId);
        encounters.requireAssignedDoctor(encounter);
        if (encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("The national EMR can only be requested during the consultation");
        }
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT p.full_name, p.nik_encrypted, p.ihs_number,
                       pr.name AS practitioner_name, pr.satusehat_practitioner_id,
                       f.name AS facility_name, f.satusehat_organization_id, f.satusehat_client_id, f.satusehat_client_secret_encrypted
                FROM t_encounter e
                JOIN m_patient p ON p.id = e.patient_id
                JOIN m_practitioner pr ON pr.id = e.practitioner_id
                JOIN m_facility f ON f.id = e.facility_id
                WHERE e.id = ? AND e.facility_id = ?""", encounterId, Current.requireFacility());

        String organizationId = required(row, "satusehat_organization_id", "The facility has no SATUSEHAT organization ID");
        Credentials credentials = new Credentials(encounter.getFacilityId(),
                required(row, "satusehat_client_id", "The facility has no SATUSEHAT client ID"),
                crypto.decrypt(required(row, "satusehat_client_secret_encrypted", "The facility has no SATUSEHAT client secret")));
        String practitionerId = required(row, "satusehat_practitioner_id", "The practitioner has no SATUSEHAT practitioner ID");

        try {
            String ihsNumber = (String) row.get("ihs_number");
            if (ihsNumber == null) {
                ihsNumber = lookUpIhsNumber(credentials, encounter.getPatientId(), row);
            }
            T link = call.apply(credentials, Map.of(
                    "patient_id", ihsNumber,
                    "patient_name", row.get("full_name"),
                    "practitioner_id", practitionerId,
                    "practitioner_name", row.get("practitioner_name"),
                    "organization_id", organizationId,
                    "organization_name", row.get("facility_name")));
            audit.record(auditAction, auditType, encounterId, encounter.getPatientId());
            return link;
        } catch (SatusehatException e) {
            if (SatusehatClient.consentRequired(e)) {
                throw ApiException.conflict("The patient has not given consent yet");
            }
            log.warn("{} for encounter {} failed: {}", auditType, encounterId, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "SATUSEHAT could not answer the national EMR request", null);
        }
    }

    private String lookUpIhsNumber(Credentials credentials, UUID patientId, Map<String, Object> row) {
        String nik = crypto.decrypt(required(row, "nik_encrypted", "The patient has no NIK, so no IHS number can be looked up"));
        String ihsNumber = client.findIhsNumberByNik(credentials, nik);
        if (ihsNumber == null) {
            throw ApiException.conflict("SATUSEHAT has no patient for this NIK");
        }
        jdbc.update("UPDATE m_patient SET ihs_number = ? WHERE id = ?", ihsNumber, patientId);
        return ihsNumber;
    }

    private static String required(Map<String, Object> row, String column, String reasonWhenMissing) {
        Object value = row.get(column);
        if (value == null || value.toString().isBlank()) {
            throw ApiException.conflict(reasonWhenMissing);
        }
        return value.toString();
    }
}
