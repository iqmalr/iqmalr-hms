package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.JournalEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, UUID> {
    List<JournalEntry> findByEntryDateBetweenOrderByCreatedAt(LocalDate from, LocalDate to);
}
