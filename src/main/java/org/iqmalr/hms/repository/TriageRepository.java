package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Triage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TriageRepository extends JpaRepository<Triage, UUID> {
    List<Triage> findByEncounterIdOrderByCreatedAt(UUID encounterId);

    List<Triage> findByEncounterIdInOrderByCreatedAt(Collection<UUID> encounterIds);
}
