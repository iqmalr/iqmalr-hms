package org.iqmalr.hms.emr;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClinicalNoteRepository extends JpaRepository<ClinicalNote, UUID> {
    Optional<ClinicalNote> findByEncounterId(UUID encounterId);

    List<ClinicalNote> findByPatientIdAndStatusOrderBySignedAtDesc(UUID patientId, ClinicalNote.Status status);
}
