package org.iqmalr.hms.pharmacy;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface MedicineRepository extends JpaRepository<Medicine, UUID> {
    Page<Medicine> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
