package org.iqmalr.hms.repository;

import org.iqmalr.hms.constant.OutboxStatus;
import org.iqmalr.hms.entity.OutboxEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
    Page<OutboxEvent> findByStatus(OutboxStatus status, Pageable pageable);

    Optional<OutboxEvent> findByTypeAndAggregateId(String type, UUID aggregateId);
}
