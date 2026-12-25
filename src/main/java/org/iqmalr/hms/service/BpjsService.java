package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.model.response.BpjsEligibility;

import java.util.UUID;

public interface BpjsService {
    BpjsEligibility eligibility(UUID patientId);

    Encounter createSep(UUID encounterId, String diagnosisCode);

    Encounter deleteSep(UUID encounterId);
}
