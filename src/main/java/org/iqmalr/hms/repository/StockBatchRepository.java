package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.StockBatch;
import org.iqmalr.hms.model.response.StockLevel;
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
    @Query("select b from StockBatch b where b.medicineId = :medicineId and b.batchNumber = :batchNumber order by b.id")
    List<StockBatch> lockByMedicineIdAndBatchNumber(UUID medicineId, String batchNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from StockBatch b
            where b.depotId is not distinct from :depotId and b.medicineId in :medicineIds
              and b.expiryDate >= :today and b.quantityOnHand > 0
            order by b.expiryDate, b.id""")
    List<StockBatch> lockDispensable(UUID depotId, Collection<UUID> medicineIds, LocalDate today);

    @Query("select b.medicineId as medicineId, b.batchNumber as batchNumber from StockBatch b where b.id = :id")
    Optional<BatchKey> findKeyById(UUID id);

    @Query("""
            select new org.iqmalr.hms.model.response.StockLevel(m.id, m.name, m.unit, sum(b.quantityOnHand),
                sum(case when b.expiryDate < :today then b.quantityOnHand else 0 end))
            from StockBatch b
            join Medicine m on m.id = b.medicineId
            where b.quantityOnHand > 0
            group by m.id, m.name, m.unit
            order by m.name""")
    List<StockLevel> levels(LocalDate today);

    interface BatchKey {
        UUID getMedicineId();

        String getBatchNumber();
    }
}
