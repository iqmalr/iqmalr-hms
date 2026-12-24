package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.ProgressNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProgressNoteRepository extends JpaRepository<ProgressNote, UUID> {
    List<ProgressNote> findByEncounterIdOrderByCreatedAt(UUID encounterId);
}
