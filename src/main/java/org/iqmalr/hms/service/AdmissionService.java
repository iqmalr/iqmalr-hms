package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.model.request.AdmissionRequest;

import java.util.List;
import java.util.UUID;

public interface AdmissionService {
    BedAssignment admit(AdmissionRequest request);

    BedAssignment transfer(UUID encounterId, UUID bedId);

    Encounter discharge(UUID encounterId);

    List<BedAssignment> listOccupied();

    List<BedAssignment> history(UUID encounterId);

    void onEncounterStatusChanged(EncounterStatusChanged event);
}
