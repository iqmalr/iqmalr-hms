package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Addendum;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AddendumRepository extends JpaRepository<Addendum, UUID> {
    List<Addendum> findByNoteIdOrderByCreatedAt(UUID noteId);
}
