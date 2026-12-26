package org.iqmalr.hms.service;

import org.iqmalr.hms.model.request.PrescriptionRequest;
import org.iqmalr.hms.model.response.PrescriptionResponse;
import java.util.UUID;

public interface PrescriptionService {
    PrescriptionResponse save(UUID encounterId, PrescriptionRequest request);

    PrescriptionResponse get(UUID encounterId);

    boolean hasItems(UUID encounterId);

    PrescriptionResponse dispense(UUID encounterId, UUID depotId);
}
