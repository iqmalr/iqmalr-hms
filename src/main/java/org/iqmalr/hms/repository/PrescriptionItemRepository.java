package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.PrescriptionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface PrescriptionItemRepository extends JpaRepository<PrescriptionItem, UUID> {
    List<PrescriptionItem> findByPrescriptionIdOrderByCreatedAt(UUID prescriptionId);

    boolean existsByPrescriptionId(UUID prescriptionId);

    @Modifying
    @Query("delete from PrescriptionItem i where i.prescriptionId = :prescriptionId")
    void deleteByPrescriptionId(UUID prescriptionId);
}
