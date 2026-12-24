package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.MedicationAdministration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MedicationAdministrationRepository extends JpaRepository<MedicationAdministration, UUID> {
    List<MedicationAdministration> findByOrderIdInOrderByCreatedAt(Collection<UUID> orderIds);
}
