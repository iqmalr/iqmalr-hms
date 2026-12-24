package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.MedicationOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MedicationOrderRepository extends JpaRepository<MedicationOrder, UUID> {
    List<MedicationOrder> findByEncounterIdOrderByCreatedAt(UUID encounterId);

    @Query("select o.encounterId from MedicationOrder o where o.id = :id")
    Optional<UUID> findEncounterIdById(UUID id);
}
