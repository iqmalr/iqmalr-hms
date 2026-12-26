package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.PurchaseOrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PurchaseOrderItemRepository extends JpaRepository<PurchaseOrderItem, UUID> {
    List<PurchaseOrderItem> findByOrderIdInOrderByCreatedAt(Collection<UUID> orderIds);
}
