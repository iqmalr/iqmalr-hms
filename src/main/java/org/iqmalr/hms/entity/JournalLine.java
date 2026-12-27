package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.Account;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_journal_line")
public class JournalLine extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID entryId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Account account;
    @Column(nullable = false, updatable = false)
    private long debit;
    @Column(nullable = false, updatable = false)
    private long credit;
}
