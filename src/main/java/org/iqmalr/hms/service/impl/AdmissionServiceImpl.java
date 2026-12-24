package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.ClinicalNoteStatus;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.entity.ClinicalNote;
import org.iqmalr.hms.repository.ClinicalNoteRepository;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.AdmissionRequest;
import org.iqmalr.hms.repository.BedAssignmentRepository;
import org.iqmalr.hms.repository.BedRepository;
import org.iqmalr.hms.repository.RoomRepository;
import org.iqmalr.hms.service.AdmissionService;
import org.iqmalr.hms.service.EncounterService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdmissionServiceImpl implements AdmissionService {
    private final BedAssignmentRepository assignments;
    private final BedRepository beds;
    private final RoomRepository rooms;
    private final EncounterRepository encounters;
    private final ClinicalNoteRepository notes;
    private final EncounterService encounterService;

    @Override
    @Transactional
    public BedAssignment admit(AdmissionRequest request) {
        lockFreeBed(request.bedId());
        if (assignments.existsByPatientIdAndReleasedAtIsNull(request.patientId())) {
            throw ApiException.conflict("The patient already occupies a bed");
        }
        Encounter encounter = encounterService.admit(request.patientId(), request.departmentId(),
                request.practitionerId(), request.sourceEncounterId());
        return assign(encounter.getId(), request.patientId(), request.bedId());
    }

    @Override
    @Transactional
    public BedAssignment transfer(UUID encounterId, UUID bedId) {
        lockEncounter(encounterId);
        BedAssignment current = activeAssignment(encounterId);
        lockFreeBed(bedId);
        current.setReleasedAt(Instant.now());
        assignments.saveAndFlush(current);
        return assign(encounterId, current.getPatientId(), bedId);
    }

    @Override
    @Transactional
    public Encounter discharge(UUID encounterId) {
        Encounter encounter = lockEncounter(encounterId);
        activeAssignment(encounterId);
        encounterService.requireAssignedDoctor(encounter);
        if (notes.findByEncounterId(encounterId).map(ClinicalNote::getStatus).orElse(null) != ClinicalNoteStatus.SIGNED) {
            throw ApiException.conflict("Sign the note before discharging the patient");
        }
        return encounterService.transition(encounterId, EncounterStatus.BILLING, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BedAssignment> listOccupied() {
        return assignments.findByReleasedAtIsNullOrderByAssignedAt();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BedAssignment> history(UUID encounterId) {
        return assignments.findByEncounterIdOrderByAssignedAt(encounterService.get(encounterId).getId());
    }

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged event) {
        if (event.to() == EncounterStatus.CANCELLED || event.to() == EncounterStatus.BILLING) {
            assignments.findByEncounterIdAndReleasedAtIsNull(event.encounter().getId())
                    .ifPresent(assignment -> assignment.setReleasedAt(Instant.now()));
        }
    }

    private Encounter lockEncounter(UUID encounterId) {
        return encounters.lockById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
    }

    private BedAssignment activeAssignment(UUID encounterId) {
        return assignments.findByEncounterIdAndReleasedAtIsNull(encounterId)
                .orElseThrow(() -> ApiException.conflict("The encounter does not occupy a bed"));
    }

    private void lockFreeBed(UUID bedId) {
        beds.lockById(bedId).orElseThrow(() -> ApiException.notFound("Bed"));
        if (assignments.existsByBedIdAndReleasedAtIsNull(bedId)) {
            throw ApiException.conflict("The bed is occupied");
        }
    }

    private BedAssignment assign(UUID encounterId, UUID patientId, UUID bedId) {
        BedAssignment assignment = new BedAssignment();
        assignment.setEncounterId(encounterId);
        assignment.setPatientId(patientId);
        assignment.setBedId(bedId);
        assignment.setDailyRate(beds.findById(bedId).flatMap(bed -> rooms.findById(bed.getRoomId()))
                .orElseThrow(() -> ApiException.notFound("Room")).getDailyRate());
        assignment.setAssignedAt(Instant.now());
        return assignments.saveAndFlush(assignment);
    }
}
