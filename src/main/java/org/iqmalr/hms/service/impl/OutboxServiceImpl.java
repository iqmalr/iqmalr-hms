package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.OutboxService;
import org.iqmalr.hms.constant.OutboxStatus;
import org.iqmalr.hms.entity.OutboxEvent;
import org.iqmalr.hms.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.event.LabResultValidated;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OutboxServiceImpl implements OutboxService {
    private final OutboxEventRepository events;

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged change) {
        if (change.to() != EncounterStatus.COMPLETED) {
            return;
        }
        OutboxEvent event = new OutboxEvent();
        event.setType(OutboxEvent.ENCOUNTER_COMPLETED);
        event.setAggregateId(change.encounter().getId());
        event.setPayload("{\"encounterId\":\"%s\"}".formatted(change.encounter().getId()));
        event.setStatus(OutboxStatus.PENDING);
        event.setNextAttemptAt(Instant.now());
        events.save(event);
    }

    @Override
    @EventListener
    @Transactional
    public void onLabResultValidated(LabResultValidated validated) {
        events.findByTypeAndAggregateId(OutboxEvent.ENCOUNTER_COMPLETED, validated.encounterId()).ifPresent(event -> {
            Instant now = Instant.now();
            Instant leasedUntil = event.getNextAttemptAt();
            event.setStatus(OutboxStatus.PENDING);
            event.setAttempts(0);
            event.setNextAttemptAt(leasedUntil.isAfter(now) ? leasedUntil.plusMillis(1) : now);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OutboxEvent> list(OutboxStatus status, Pageable pageable) {
        return status == null ? events.findAll(pageable) : events.findByStatus(status, pageable);
    }

    @Override
    @Transactional
    public OutboxEvent retry(UUID eventId) {
        OutboxEvent event = events.findById(eventId).orElseThrow(() -> ApiException.notFound("Outbox event"));
        if (event.getStatus() != OutboxStatus.DEAD) {
            throw ApiException.conflict("Only a DEAD event can be retried");
        }
        event.setStatus(OutboxStatus.PENDING);
        event.setAttempts(0);
        event.setNextAttemptAt(Instant.now());
        return events.save(event);
    }
}
