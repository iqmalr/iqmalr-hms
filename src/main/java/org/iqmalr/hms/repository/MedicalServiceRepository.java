package org.iqmalr.hms.repository;

import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.entity.MedicalService;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MedicalServiceRepository extends JpaRepository<MedicalService, UUID> {
    Optional<MedicalService> findFirstByCategory(ServiceCategory category);
}
