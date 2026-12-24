package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findByInvoiceIdOrderByCreatedAt(UUID invoiceId);

    List<Payment> findByEncounterIdAndInvoiceIdIsNullAndVoidedAtIsNull(UUID encounterId);

    @Query("select p.invoiceId from Payment p where p.id = :id")
    Optional<UUID> findInvoiceIdById(UUID id);

    @Query("select coalesce(sum(p.amount), 0L) from Payment p where p.invoiceId = :invoiceId and p.voidedAt is null")
    long sumActiveByInvoiceId(UUID invoiceId);

    @Query("select p from Payment p where p.createdAt >= :from and p.createdAt < :to order by p.createdAt")
    List<Payment> findCreatedBetween(Instant from, Instant to);
}
