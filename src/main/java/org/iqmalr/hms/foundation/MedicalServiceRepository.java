package org.iqmalr.hms.foundation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MedicalServiceRepository extends JpaRepository<MedicalService, UUID> {
    Optional<MedicalService> findFirstByCategory(MedicalService.Category category);
}
