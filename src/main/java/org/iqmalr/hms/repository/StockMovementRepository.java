package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID> {
    List<StockMovement> findByBatchIdOrderByCreatedAt(UUID batchId);
}
