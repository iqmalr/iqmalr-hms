package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.SurgeryBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SurgeryBookingRepository extends JpaRepository<SurgeryBooking, UUID> {
    Optional<SurgeryBooking> findByOrderId(UUID orderId);

    boolean existsByOrderId(UUID orderId);

    List<SurgeryBooking> findByStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAt(Instant from, Instant until);

    @Modifying
    @Query("delete from SurgeryBooking b where b.orderId = :orderId")
    void deleteByOrderId(UUID orderId);

    @Modifying
    @Query("""
            delete from SurgeryBooking b where b.orderId in (
                select o.id from ServiceOrder o
                where o.encounterId = :encounterId and o.status = org.iqmalr.hms.constant.OrderStatus.ORDERED)""")
    void deletePendingByEncounterId(UUID encounterId);
}
