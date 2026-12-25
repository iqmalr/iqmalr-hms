package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Triage;
import org.iqmalr.hms.model.request.TriageRequest;
import org.iqmalr.hms.model.response.EmergencyVisit;

import java.util.List;
import java.util.UUID;

public interface TriageService {
    Triage record(UUID encounterId, TriageRequest request);

    List<Triage> history(UUID encounterId);

    List<EmergencyVisit> openVisits();
}
