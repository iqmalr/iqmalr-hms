package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.AllergyCategory;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.entity.Bed;
import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.entity.DietOrder;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.Patient;
import org.iqmalr.hms.entity.PatientAllergy;
import org.iqmalr.hms.entity.Room;
import org.iqmalr.hms.entity.Ward;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.DietOrderRequest;
import org.iqmalr.hms.model.response.DietListEntry;
import org.iqmalr.hms.repository.BedAssignmentRepository;
import org.iqmalr.hms.repository.BedRepository;
import org.iqmalr.hms.repository.DietOrderRepository;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.PatientAllergyRepository;
import org.iqmalr.hms.repository.PatientRepository;
import org.iqmalr.hms.repository.RoomRepository;
import org.iqmalr.hms.repository.WardRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.DietService;
import org.iqmalr.hms.service.EncounterService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DietServiceImpl implements DietService {
    private final DietOrderRepository diets;
    private final EncounterRepository encounters;
    private final EncounterService encounterService;
    private final BedAssignmentRepository assignments;
    private final BedRepository beds;
    private final RoomRepository rooms;
    private final WardRepository wards;
    private final PatientRepository patients;
    private final PatientAllergyRepository allergies;
    private final AuditService audit;

    @Override
    @Transactional
    public DietOrder order(UUID encounterId, DietOrderRequest request) {
        Encounter encounter = encounters.lockById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
        if (encounter.getType() != EncounterType.IMP || encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("Diet orders work only during an inpatient stay");
        }
        if (!Current.hasRole(Role.NUTRITIONIST)) {
            encounterService.requireAssignedDoctor(encounter);
        }
        diets.findByEncounterIdAndStoppedAtIsNull(encounterId).ifPresent(previous -> {
            previous.setStoppedAt(Instant.now());
            diets.saveAndFlush(previous);
        });
        DietOrder diet = new DietOrder();
        diet.setEncounterId(encounterId);
        diet.setForm(request.form());
        diet.setInstructions(request.instructions());
        diet.setOrderedBy(Current.userId());
        return diets.save(diet);
    }

    @Override
    @Transactional
    public List<DietOrder> history(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        audit.record(AuditService.READ, "DietOrder", encounterId, encounter.getPatientId());
        return diets.findByEncounterIdOrderByCreatedAt(encounterId);
    }

    @Override
    @Transactional
    public List<DietListEntry> dietList() {
        List<BedAssignment> occupied = assignments.findByReleasedAtIsNullOrderByAssignedAt();
        Map<UUID, DietOrder> active = diets.findByEncounterIdInAndStoppedAtIsNull(
                        occupied.stream().map(BedAssignment::getEncounterId).toList()).stream()
                .collect(Collectors.toMap(DietOrder::getEncounterId, Function.identity()));
        return occupied.stream()
                .map(assignment -> entry(assignment, active.get(assignment.getEncounterId())))
                .sorted(Comparator.comparing(DietListEntry::ward)
                        .thenComparing(DietListEntry::room)
                        .thenComparing(DietListEntry::bed))
                .toList();
    }

    private DietListEntry entry(BedAssignment assignment, DietOrder diet) {
        Bed bed = beds.findById(assignment.getBedId()).orElseThrow(() -> ApiException.notFound("Bed"));
        Room room = rooms.findById(bed.getRoomId()).orElseThrow(() -> ApiException.notFound("Room"));
        Ward ward = wards.findById(room.getWardId()).orElseThrow(() -> ApiException.notFound("Ward"));
        Patient patient = patients.findById(assignment.getPatientId()).orElseThrow(() -> ApiException.notFound("Patient"));
        audit.record(AuditService.READ, "DietList", assignment.getEncounterId(), patient.getId());
        return new DietListEntry(ward.getName(), room.getName(), bed.getCode(), assignment.getEncounterId(),
                patient.getMrn(), patient.getFullName(), foodAllergies(patient.getId()), diet);
    }

    private List<String> foodAllergies(UUID patientId) {
        return allergies.findByPatientId(patientId).stream()
                .filter(allergy -> allergy.getMedicineId() == null)
                .filter(allergy -> allergy.getCategory() == null || allergy.getCategory() == AllergyCategory.FOOD)
                .map(PatientAllergy::getSubstanceText)
                .toList();
    }
}
