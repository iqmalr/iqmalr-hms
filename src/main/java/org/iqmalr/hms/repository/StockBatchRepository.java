package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.StockBatch;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockBatchRepository extends JpaRepository<StockBatch, UUID> {
    List<StockBatch> findByMedicineIdOrderByExpiryDate(UUID medicineId);

    List<StockBatch> findAllByOrderByExpiryDate();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from StockBatch b where b.id = :id")
    Optional<StockBatch> lockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from StockBatch b where b.medicineId = :medicineId and b.batchNumber = :batchNumber")
    Optional<StockBatch> lockByMedicineIdAndBatchNumber(UUID medicineId, String batchNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from StockBatch b
            where b.medicineId in :medicineIds and b.expiryDate >= :today and b.quantityOnHand > 0
            order by b.expiryDate, b.id""")
    List<StockBatch> lockDispensable(Collection<UUID> medicineIds, LocalDate today);
}
