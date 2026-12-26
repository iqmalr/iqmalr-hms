package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.ReferralDirection;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.Referral;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.ReferralRequest;
import org.iqmalr.hms.repository.Icd10Repository;
import org.iqmalr.hms.repository.ReferralRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.ReferralService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReferralServiceImpl implements ReferralService {
    private final ReferralRepository referrals;
    private final Icd10Repository icd10;
    private final EncounterService encounterService;
    private final AuditService audit;

    @Override
    @Transactional
    public Referral record(UUID encounterId, ReferralRequest request) {
        if (request.direction() == ReferralDirection.OUT && !Current.hasRole(Role.DOCTOR)) {
            throw ApiException.forbidden("Only a doctor can refer a patient out");
        }
        if (encounterService.get(encounterId).getStatus() == EncounterStatus.CANCELLED) {
            throw ApiException.conflict("The encounter is cancelled");
        }
        if (icd10.findByCodeIn(List.of(request.diagnosisCode())).isEmpty()) {
            throw ApiException.badRequest("Unknown ICD-10 code " + request.diagnosisCode());
        }
        Referral referral = new Referral();
        referral.setEncounterId(encounterId);
        referral.setDirection(request.direction());
        referral.setFacilityName(request.facilityName().trim());
        referral.setReferralNumber(request.referralNumber());
        referral.setDiagnosisCode(request.diagnosisCode());
        referral.setReason(request.reason().trim());
        referral.setRecordedBy(Current.userId());
        return referrals.save(referral);
    }

    @Override
    @Transactional
    public List<Referral> history(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        audit.record(AuditService.READ, "Referral", encounterId, encounter.getPatientId());
        return referrals.findByEncounterIdOrderByCreatedAt(encounterId);
    }
}
