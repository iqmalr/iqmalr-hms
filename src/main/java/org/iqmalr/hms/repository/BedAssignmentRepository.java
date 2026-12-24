package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.BedAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BedAssignmentRepository extends JpaRepository<BedAssignment, UUID> {
    boolean existsByBedIdAndReleasedAtIsNull(UUID bedId);

    boolean existsByPatientIdAndReleasedAtIsNull(UUID patientId);

    Optional<BedAssignment> findByEncounterIdAndReleasedAtIsNull(UUID encounterId);

    List<BedAssignment> findByReleasedAtIsNullOrderByAssignedAt();

    List<BedAssignment> findByEncounterIdOrderByAssignedAt(UUID encounterId);
}
