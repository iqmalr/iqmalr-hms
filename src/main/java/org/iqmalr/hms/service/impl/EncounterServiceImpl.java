package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.PatientService;
import org.iqmalr.hms.model.request.EmergencyRequest;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.constant.PractitionerType;
import org.iqmalr.hms.repository.DepartmentRepository;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.EncounterStatusHistory;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.EncounterStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.repository.MedicalServiceRepository;
import org.iqmalr.hms.entity.PracticeSchedule;
import org.iqmalr.hms.repository.PracticeScheduleRepository;
import org.iqmalr.hms.entity.Practitioner;
import org.iqmalr.hms.repository.PractitionerRepository;
import org.iqmalr.hms.repository.PatientRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EncounterServiceImpl implements EncounterService {
    private static final Set<EncounterStatus> ADMITTABLE = EnumSet.of(
            EncounterStatus.IN_CONSULTATION, EncounterStatus.PHARMACY, EncounterStatus.BILLING, EncounterStatus.COMPLETED);

    private final EncounterRepository encounters;
    private final DepartmentRepository departments;
    private final EncounterStatusHistoryRepository histories;
    private final PracticeScheduleRepository schedules;
    private final PractitionerRepository practitioners;
    private final MedicalServiceRepository services;
    private final PatientRepository patients;
    private final ApplicationEventPublisher events;
    private final JdbcTemplate jdbc;
    private final PatientService patientService;

    @Override
    @Transactional
    public Encounter register(UUID patientId, UUID scheduleId, LocalDate visitDate) {
        UUID facilityId = Current.requireFacility();
        PracticeSchedule schedule = schedules.findById(scheduleId).orElseThrow(() -> ApiException.notFound("Schedule"));
        if (!patients.existsById(patientId)) {
            throw ApiException.notFound("Patient");
        }
        if (visitDate.isBefore(Current.today())) {
            throw ApiException.badRequest("visitDate cannot be in the past");
        }
        if (visitDate.getDayOfWeek() != schedule.getDayOfWeek()) {
            throw ApiException.badRequest("The schedule does not run on " + visitDate.getDayOfWeek());
        }
        if (services.findFirstByCategory(ServiceCategory.REGISTRATION).isEmpty()) {
            throw ApiException.conflict("This facility has no registration fee service; an admin must create one first");
        }
        Integer queueNumber = jdbc.queryForObject("""
                        INSERT INTO t_queue_counter (facility_id, department_id, visit_date, last_number)
                        VALUES (?, ?, ?, 1)
                        ON CONFLICT (facility_id, department_id, visit_date)
                        DO UPDATE SET last_number = t_queue_counter.last_number + 1
                        RETURNING last_number""",
                Integer.class, facilityId, schedule.getDepartmentId(), visitDate);
        if (encounters.countByScheduleIdAndVisitDateAndStatusNot(scheduleId, visitDate, EncounterStatus.CANCELLED) >= schedule.getQuota()) {
            throw ApiException.conflict("The schedule quota for this date is full");
        }
        if (encounters.existsByPatientIdAndDepartmentIdAndVisitDateAndTypeAndStatusNot(
                patientId, schedule.getDepartmentId(), visitDate, EncounterType.AMB, EncounterStatus.CANCELLED)) {
            throw ApiException.conflict("The patient already has an encounter in this department on this date");
        }
        Encounter encounter = new Encounter();
        encounter.setPatientId(patientId);
        encounter.setScheduleId(scheduleId);
        encounter.setDepartmentId(schedule.getDepartmentId());
        encounter.setPractitionerId(schedule.getPractitionerId());
        encounter.setVisitDate(visitDate);
        encounter.setQueueNumber(Objects.requireNonNull(queueNumber));
        encounter.setStatus(EncounterStatus.REGISTERED);
        encounters.save(encounter);
        recordHistory(encounter, null, null);
        return encounter;
    }

    @Override
    @Transactional
    public Encounter admit(UUID patientId, UUID departmentId, UUID practitionerId, UUID sourceEncounterId) {
        requireWalkIn(patientId, departmentId, practitionerId);
        if (sourceEncounterId != null) {
            requireAdmittable(get(sourceEncounterId), patientId);
        }
        Encounter encounter = createWalkIn(EncounterType.IMP, patientId, departmentId, practitionerId, sourceEncounterId);
        return transition(encounter.getId(), EncounterStatus.IN_CONSULTATION, null);
    }

    @Override
    @Transactional
    public Encounter registerEmergency(EmergencyRequest request) {
        if ((request.patientId() == null) == (request.unidentified() == null)) {
            throw ApiException.badRequest("Provide either patientId or unidentified");
        }
        if (services.findFirstByCategory(ServiceCategory.REGISTRATION).isEmpty()) {
            throw ApiException.conflict("This facility has no registration fee service; an admin must create one first");
        }
        UUID patientId = request.patientId() != null ? request.patientId()
                : patientService.registerUnidentified(request.unidentified().sex(), request.unidentified().estimatedAge()).id();
        requireWalkIn(patientId, request.departmentId(), request.practitionerId());
        return createWalkIn(EncounterType.EMER, patientId, request.departmentId(), request.practitionerId(), null);
    }

    @Override
    @Transactional
    public Encounter transition(UUID encounterId, EncounterStatus target, String reason) {
        Encounter encounter = get(encounterId);
        EncounterStatus from = encounter.getStatus();
        if (!encounter.getType().allows(from, target)) {
            throw ApiException.conflict("An encounter cannot move from " + from + " to " + target);
        }
        if (target == EncounterStatus.CANCELLED && !StringUtils.hasText(reason)) {
            throw ApiException.badRequest("A reason is required to cancel an encounter");
        }
        if (target == EncounterStatus.CANCELLED && encounter.getSepNumber() != null) {
            throw ApiException.conflict("Delete the SEP before cancelling the encounter");
        }
        encounter.setStatus(target);
        encounters.saveAndFlush(encounter);
        recordHistory(encounter, from, reason);
        events.publishEvent(new EncounterStatusChanged(encounter, from, target));
        return encounter;
    }

    @Override
    @Transactional(readOnly = true)
    public Encounter get(UUID encounterId) {
        return encounters.findById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Encounter> queue(UUID departmentId, LocalDate date) {
        return encounters.findByDepartmentIdAndVisitDateAndTypeOrderByQueueNumber(
                departmentId, date == null ? Current.today() : date, EncounterType.AMB);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EncounterStatusHistory> history(UUID encounterId) {
        return histories.findByEncounterIdOrderByCreatedAt(get(encounterId).getId());
    }

    @Override
    @Transactional(readOnly = true)
    public void requireAssignedDoctor(Encounter encounter) {
        UUID assignedUserId = practitioners.findById(encounter.getPractitionerId()).map(Practitioner::getUserId).orElse(null);
        if (assignedUserId == null || !assignedUserId.equals(Current.userId())) {
            throw ApiException.forbidden("Only the encounter's doctor can do this");
        }
    }

    private void requireWalkIn(UUID patientId, UUID departmentId, UUID practitionerId) {
        if (!patients.existsById(patientId)) {
            throw ApiException.notFound("Patient");
        }
        if (!departments.existsById(departmentId)) {
            throw ApiException.notFound("Department");
        }
        Practitioner practitioner = practitioners.findById(practitionerId).orElseThrow(() -> ApiException.notFound("Practitioner"));
        if (practitioner.getType() != PractitionerType.DOCTOR) {
            throw ApiException.badRequest("The attending practitioner must be a doctor");
        }
    }

    private Encounter createWalkIn(EncounterType type, UUID patientId, UUID departmentId, UUID practitionerId, UUID sourceEncounterId) {
        Encounter encounter = new Encounter();
        encounter.setType(type);
        encounter.setPatientId(patientId);
        encounter.setDepartmentId(departmentId);
        encounter.setPractitionerId(practitionerId);
        encounter.setSourceEncounterId(sourceEncounterId);
        encounter.setVisitDate(Current.today());
        encounter.setStatus(EncounterStatus.REGISTERED);
        encounters.saveAndFlush(encounter);
        recordHistory(encounter, null, null);
        return encounter;
    }

    private static void requireAdmittable(Encounter source, UUID patientId) {
        if (source.getType() == EncounterType.IMP || !source.getPatientId().equals(patientId)) {
            throw ApiException.badRequest("The source encounter must be an outpatient or emergency encounter of this patient");
        }
        if (!ADMITTABLE.contains(source.getStatus())) {
            throw ApiException.conflict("A patient cannot be admitted from a " + source.getStatus() + " encounter");
        }
    }

    private void recordHistory(Encounter encounter, EncounterStatus from, String reason) {
        EncounterStatusHistory history = new EncounterStatusHistory();
        history.setEncounterId(encounter.getId());
        history.setFromStatus(from);
        history.setToStatus(encounter.getStatus());
        history.setUserId(Current.userId());
        history.setReason(reason);
        histories.save(history);
    }
}
