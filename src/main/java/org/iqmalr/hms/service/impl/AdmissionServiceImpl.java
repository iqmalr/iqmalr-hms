package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.event.EncounterStatusChanged;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.AdmissionRequest;
import org.iqmalr.hms.repository.BedAssignmentRepository;
import org.iqmalr.hms.repository.BedRepository;
import org.iqmalr.hms.service.AdmissionService;
import org.iqmalr.hms.service.EncounterService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdmissionServiceImpl implements AdmissionService {
    private final BedAssignmentRepository assignments;
    private final BedRepository beds;
    private final EncounterService encounterService;

    @Override
    @Transactional
    public BedAssignment admit(AdmissionRequest request) {
        beds.lockById(request.bedId()).orElseThrow(() -> ApiException.notFound("Bed"));
        if (assignments.existsByBedIdAndReleasedAtIsNull(request.bedId())) {
            throw ApiException.conflict("The bed is occupied");
        }
        if (assignments.existsByPatientIdAndReleasedAtIsNull(request.patientId())) {
            throw ApiException.conflict("The patient already occupies a bed");
        }
        Encounter encounter = encounterService.admit(request.patientId(), request.departmentId(),
                request.practitionerId(), request.sourceEncounterId());
        BedAssignment assignment = new BedAssignment();
        assignment.setEncounterId(encounter.getId());
        assignment.setPatientId(request.patientId());
        assignment.setBedId(request.bedId());
        assignment.setAssignedAt(Instant.now());
        return assignments.saveAndFlush(assignment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BedAssignment> listOccupied() {
        return assignments.findByReleasedAtIsNullOrderByAssignedAt();
    }

    @Override
    @EventListener
    @Transactional
    public void onEncounterStatusChanged(EncounterStatusChanged event) {
        if (event.to() == EncounterStatus.CANCELLED) {
            assignments.findByEncounterIdAndReleasedAtIsNull(event.encounter().getId())
                    .ifPresent(assignment -> assignment.setReleasedAt(Instant.now()));
        }
    }
}
