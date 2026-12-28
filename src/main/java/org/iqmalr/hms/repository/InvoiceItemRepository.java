package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.InvoiceItem;
import org.iqmalr.hms.model.response.RevenueByType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, UUID> {
    List<InvoiceItem> findByInvoiceIdOrderByCreatedAt(UUID invoiceId);

    @Query("""
            select new org.iqmalr.hms.model.response.RevenueByType(i.type, count(i), sum(i.amount))
            from InvoiceItem i
            where i.createdAt >= :from and i.createdAt < :to
            group by i.type
            order by i.type""")
    List<RevenueByType> revenue(Instant from, Instant to);
}
