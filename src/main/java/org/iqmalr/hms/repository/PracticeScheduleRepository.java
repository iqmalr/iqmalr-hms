package org.iqmalr.hms.repository;

import org.iqmalr.hms.entity.PracticeSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public interface PracticeScheduleRepository extends JpaRepository<PracticeSchedule, UUID> {
    List<PracticeSchedule> findByDepartmentId(UUID departmentId);

    @Query(value = """
            select count(*) from m_practice_schedule
            where deleted_at is null and practitioner_id = :practitionerId and day_of_week = :dayOfWeek
              and start_time < :endTime and end_time > :startTime and id <> :excludedId""", nativeQuery = true)
    long countOverlapping(UUID practitionerId, String dayOfWeek, LocalTime startTime, LocalTime endTime, UUID excludedId);
}
