package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.DietOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DietOrderRepository extends JpaRepository<DietOrder, UUID> {
    Optional<DietOrder> findByEncounterIdAndStoppedAtIsNull(UUID encounterId);

    List<DietOrder> findByEncounterIdInAndStoppedAtIsNull(Collection<UUID> encounterIds);

    List<DietOrder> findByEncounterIdOrderByCreatedAt(UUID encounterId);
}
