package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.ServiceOrder;
import org.iqmalr.hms.event.EncounterStatusChanged;

import java.util.List;
import java.util.UUID;

public interface ServiceOrderService {
    ServiceOrder order(UUID encounterId, UUID serviceId);

    ServiceOrder perform(UUID orderId, String specimen, String specimenCode);

    ServiceOrder recordResult(UUID orderId, String result, String impression);

    ServiceOrder validate(UUID orderId);

    ServiceOrder cancel(UUID orderId, String reason);

    List<ServiceOrder> list(UUID encounterId);

    List<ServiceOrder> laboratoryWorklist();

    List<ServiceOrder> radiologyWorklist();

    void onEncounterStatusChanged(EncounterStatusChanged event);
}
