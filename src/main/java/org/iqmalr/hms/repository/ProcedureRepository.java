package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Procedure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface ProcedureRepository extends JpaRepository<Procedure, UUID> {
    List<Procedure> findByNoteId(UUID noteId);

    @Modifying
    @Query("delete from Procedure p where p.noteId = :noteId")
    void deleteByNoteId(UUID noteId);
}
