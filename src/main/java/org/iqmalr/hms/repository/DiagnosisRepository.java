package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Diagnosis;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface DiagnosisRepository extends JpaRepository<Diagnosis, UUID> {
    List<Diagnosis> findByNoteId(UUID noteId);

    boolean existsByNoteIdAndPrimaryTrue(UUID noteId);

    @Modifying
    @Query("delete from Diagnosis d where d.noteId = :noteId")
    void deleteByNoteId(UUID noteId);
}
