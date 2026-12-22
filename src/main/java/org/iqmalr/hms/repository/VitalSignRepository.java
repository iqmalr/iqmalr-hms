package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.VitalSign;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VitalSignRepository extends JpaRepository<VitalSign, UUID> {
    List<VitalSign> findByEncounterIdOrderByCreatedAt(UUID encounterId);
}
