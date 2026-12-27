package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.JournalSource;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_journal_entry")
public class JournalEntry extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private LocalDate entryDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private JournalSource source;
    @Column(updatable = false)
    private UUID reference;
    @Column(updatable = false)
    private String description;
    @Column(nullable = false, updatable = false)
    private UUID postedBy;
}
