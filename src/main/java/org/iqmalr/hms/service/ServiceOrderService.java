package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.ServiceOrder;
import org.iqmalr.hms.event.EncounterStatusChanged;

import java.util.List;
import java.util.UUID;

public interface ServiceOrderService {
    ServiceOrder order(UUID encounterId, UUID serviceId);

    ServiceOrder perform(UUID orderId);

    ServiceOrder recordResult(UUID orderId, String result);

    ServiceOrder cancel(UUID orderId, String reason);

    List<ServiceOrder> list(UUID encounterId);

    void onEncounterStatusChanged(EncounterStatusChanged event);
}
