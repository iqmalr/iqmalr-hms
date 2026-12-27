package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.JournalLine;
import org.iqmalr.hms.model.response.AccountBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface JournalLineRepository extends JpaRepository<JournalLine, UUID> {
    List<JournalLine> findByEntryIdIn(Collection<UUID> entryIds);

    @Query("""
            select new org.iqmalr.hms.model.response.AccountBalance(l.account, sum(l.debit), sum(l.credit))
            from JournalLine l, JournalEntry e
            where e.id = l.entryId and e.entryDate between :from and :to
            group by l.account
            order by l.account""")
    List<AccountBalance> balances(LocalDate from, LocalDate to);
}
