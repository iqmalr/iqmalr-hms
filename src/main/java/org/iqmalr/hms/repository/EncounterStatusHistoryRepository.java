package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.EncounterStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EncounterStatusHistoryRepository extends JpaRepository<EncounterStatusHistory, UUID> {
    List<EncounterStatusHistory> findByEncounterIdOrderByCreatedAt(UUID encounterId);
}
