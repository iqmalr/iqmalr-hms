package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PatientRepository extends JpaRepository<Patient, UUID>, JpaSpecificationExecutor<Patient> {
    Optional<Patient> findByNikHash(String nikHash);

    List<Patient> findByFullNameIgnoreCaseAndBirthDate(String fullName, LocalDate birthDate);
}
