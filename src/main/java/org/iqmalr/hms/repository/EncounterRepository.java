package org.iqmalr.hms.repository;

import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.model.response.VisitCount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EncounterRepository extends JpaRepository<Encounter, UUID> {
    boolean existsBySourceEncounterIdAndStatusNot(UUID sourceEncounterId, EncounterStatus status);

    long countByScheduleIdAndVisitDateAndStatusNot(UUID scheduleId, LocalDate visitDate, EncounterStatus status);

    boolean existsByPatientIdAndDepartmentIdAndVisitDateAndTypeAndStatusNot(UUID patientId, UUID departmentId, LocalDate visitDate, EncounterType type, EncounterStatus status);

    List<Encounter> findByDepartmentIdAndVisitDateAndTypeOrderByQueueNumber(UUID departmentId, LocalDate visitDate, EncounterType type);

    List<Encounter> findByTypeAndStatusInOrderByCreatedAt(EncounterType type, Collection<EncounterStatus> statuses);

    @Query("""
            select new org.iqmalr.hms.model.response.VisitCount(e.departmentId, d.name, e.type, e.status, count(e))
            from Encounter e left join Department d on d.id = e.departmentId
            where e.visitDate between :from and :to
            group by e.departmentId, d.name, e.type, e.status
            order by d.name, e.type, e.status""")
    List<VisitCount> countVisits(LocalDate from, LocalDate to);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Encounter e where e.id = :id")
    Optional<Encounter> lockById(UUID id);
}
