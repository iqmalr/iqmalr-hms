package org.iqmalr.hms.repository;

import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.entity.Encounter;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface EncounterRepository extends JpaRepository<Encounter, UUID> {
    long countByScheduleIdAndVisitDateAndStatusNot(UUID scheduleId, LocalDate visitDate, EncounterStatus status);

    boolean existsByPatientIdAndDepartmentIdAndVisitDateAndStatusNot(UUID patientId, UUID departmentId, LocalDate visitDate, EncounterStatus status);

    List<Encounter> findByDepartmentIdAndVisitDateOrderByQueueNumber(UUID departmentId, LocalDate visitDate);
}
