package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.constant.TriageLevel;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.Triage;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.TriageRequest;
import org.iqmalr.hms.model.response.EmergencyVisit;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.TriageRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.TriageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TriageServiceImpl implements TriageService {
    private static final List<EncounterStatus> OPEN = List.of(EncounterStatus.REGISTERED, EncounterStatus.IN_CONSULTATION);

    private final TriageRepository triages;
    private final EncounterRepository encounters;
    private final EncounterService encounterService;
    private final AuditService audit;

    @Override
    @Transactional
    public Triage record(UUID encounterId, TriageRequest request) {
        Encounter encounter = encounterService.get(encounterId);
        if (encounter.getType() != EncounterType.EMER || !OPEN.contains(encounter.getStatus())) {
            throw ApiException.conflict("Triage can be recorded only during an open emergency visit");
        }
        Triage triage = new Triage();
        triage.setEncounterId(encounterId);
        triage.setLevel(request.level());
        triage.setArrivalMode(request.arrivalMode());
        triage.setReferred(request.referred());
        triage.setChiefComplaint(request.chiefComplaint().trim());
        triage.setAirway(request.airway());
        triage.setBreathing(request.breathing());
        triage.setCirculation(request.circulation());
        triage.setDisability(request.disability());
        triage.setExposure(request.exposure());
        triage.setRecordedBy(Current.userId());
        return triages.save(triage);
    }

    @Override
    @Transactional
    public List<Triage> history(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        audit.record(AuditService.READ, "Triage", encounterId, encounter.getPatientId());
        return triages.findByEncounterIdOrderByCreatedAt(encounterId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmergencyVisit> openVisits() {
        List<Encounter> open = encounters.findByTypeAndStatusInOrderByCreatedAt(EncounterType.EMER, OPEN);
        Map<UUID, TriageLevel> latest = triages.findByEncounterIdInOrderByCreatedAt(open.stream().map(Encounter::getId).toList())
                .stream()
                .collect(Collectors.toMap(Triage::getEncounterId, Triage::getLevel, (earlier, later) -> later));
        return open.stream()
                .map(encounter -> new EmergencyVisit(encounter, latest.get(encounter.getId())))
                .sorted(Comparator.comparing(EmergencyVisit::level, Comparator.nullsFirst(Comparator.<TriageLevel>naturalOrder())))
                .toList();
    }
}
