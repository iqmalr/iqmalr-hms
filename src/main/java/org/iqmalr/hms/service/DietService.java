package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.DietOrder;
import org.iqmalr.hms.model.request.DietOrderRequest;
import org.iqmalr.hms.model.response.DietListEntry;

import java.util.List;
import java.util.UUID;

public interface DietService {
    DietOrder order(UUID encounterId, DietOrderRequest request);

    List<DietOrder> history(UUID encounterId);

    List<DietListEntry> dietList();
}
