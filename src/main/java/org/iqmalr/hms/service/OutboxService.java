package org.iqmalr.hms.service;

import org.iqmalr.hms.constant.OutboxStatus;
import org.iqmalr.hms.entity.OutboxEvent;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.event.LabResultValidated;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

public interface OutboxService {
    void onEncounterStatusChanged(EncounterStatusChanged change);

    Page<OutboxEvent> list(OutboxStatus status, Pageable pageable);

    OutboxEvent retry(UUID eventId);

    void onLabResultValidated(LabResultValidated validated);
}
