package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.DispenseItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DispenseItemRepository extends JpaRepository<DispenseItem, UUID> {
    List<DispenseItem> findByPrescriptionItemIdIn(Collection<UUID> prescriptionItemIds);
}
