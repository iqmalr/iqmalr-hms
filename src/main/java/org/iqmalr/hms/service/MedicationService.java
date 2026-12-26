package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.MedicationAdministration;
import org.iqmalr.hms.entity.MedicationOrder;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.model.request.MedicationOrderRequest;
import org.iqmalr.hms.model.response.MedicationOrderResponse;

import java.util.List;
import java.util.UUID;

public interface MedicationService {
    MedicationOrder order(UUID encounterId, MedicationOrderRequest request);

    MedicationAdministration administer(UUID orderId, UUID depotId);

    MedicationOrder stop(UUID orderId, String reason);

    List<MedicationOrderResponse> list(UUID encounterId);

    void onEncounterStatusChanged(EncounterStatusChanged event);
}
