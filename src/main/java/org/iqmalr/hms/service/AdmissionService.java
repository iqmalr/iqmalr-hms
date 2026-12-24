package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.model.request.AdmissionRequest;

import java.util.List;

public interface AdmissionService {
    BedAssignment admit(AdmissionRequest request);

    List<BedAssignment> listOccupied();

    void onEncounterStatusChanged(EncounterStatusChanged event);
}
