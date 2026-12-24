package org.iqmalr.hms.repository;

import org.iqmalr.hms.constant.OrderStatus;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.entity.ServiceOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceOrderRepository extends JpaRepository<ServiceOrder, UUID> {
    List<ServiceOrder> findByEncounterIdOrderByCreatedAt(UUID encounterId);

    List<ServiceOrder> findByEncounterIdAndStatusInOrderByCreatedAt(UUID encounterId, Collection<OrderStatus> statuses);

    List<ServiceOrder> findByCategoryAndStatusInOrderByCreatedAt(ServiceCategory category, Collection<OrderStatus> statuses);

    boolean existsByEncounterIdAndStatus(UUID encounterId, OrderStatus status);

    @Query("select o.encounterId from ServiceOrder o where o.id = :id")
    Optional<UUID> findEncounterIdById(UUID id);
}
