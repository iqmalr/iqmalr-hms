package org.iqmalr.hms.service;

import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.EncounterStatusHistory;
import org.iqmalr.hms.model.request.EmergencyRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface EncounterService {
    Encounter register(UUID patientId, UUID scheduleId, LocalDate visitDate);

    Encounter admit(UUID patientId, UUID departmentId, UUID practitionerId, UUID sourceEncounterId);

    Encounter registerEmergency(EmergencyRequest request);

    Encounter transition(UUID encounterId, EncounterStatus target, String reason);

    Encounter get(UUID encounterId);

    List<Encounter> queue(UUID departmentId, LocalDate date);

    List<EncounterStatusHistory> history(UUID encounterId);

    void requireAssignedDoctor(Encounter encounter);
}
