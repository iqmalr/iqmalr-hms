package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.MedicinePrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MedicinePriceRepository extends JpaRepository<MedicinePrice, UUID> {
    Optional<MedicinePrice> findByMedicineId(UUID medicineId);
}
