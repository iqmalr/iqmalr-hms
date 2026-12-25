package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.EncounterService;
import org.iqmalr.hms.service.NoteService;
import org.iqmalr.hms.service.PrescriptionService;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.constant.ClinicalNoteStatus;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.entity.Addendum;
import org.iqmalr.hms.entity.ClinicalNote;
import org.iqmalr.hms.entity.Diagnosis;
import org.iqmalr.hms.entity.Procedure;
import org.iqmalr.hms.entity.VitalSign;
import org.iqmalr.hms.repository.AddendumRepository;
import org.iqmalr.hms.repository.ClinicalNoteRepository;
import org.iqmalr.hms.repository.DiagnosisRepository;
import org.iqmalr.hms.repository.ProcedureRepository;
import org.iqmalr.hms.repository.VitalSignRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.entity.FacilityEntity;
import org.iqmalr.hms.model.request.DiagnosisRequest;
import org.iqmalr.hms.model.request.NoteRequest;
import org.iqmalr.hms.model.response.NoteResponse;
import org.iqmalr.hms.model.request.ProcedureRequest;
import org.iqmalr.hms.model.request.VitalSignRequest;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.entity.ProgressNote;
import org.iqmalr.hms.model.request.ProgressNoteRequest;
import org.iqmalr.hms.repository.ProgressNoteRepository;
import org.iqmalr.hms.repository.Icd10Repository;
import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.repository.MedicalServiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NoteServiceImpl implements NoteService {
    private static final String NOTE = "ClinicalNote";

    private final ClinicalNoteRepository notes;
    private final DiagnosisRepository diagnoses;
    private final ProcedureRepository procedures;
    private final AddendumRepository addenda;
    private final ProgressNoteRepository progressNotes;
    private final VitalSignRepository vitalSigns;
    private final Icd10Repository icd10;
    private final MedicalServiceRepository services;
    private final EncounterService encounterService;
    private final PrescriptionService prescriptionService;
    private final AuditService audit;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public VitalSign recordVitalSign(UUID encounterId, VitalSignRequest request) {
        Encounter encounter = encounterService.get(encounterId);
        if (encounter.getStatus() != EncounterStatus.WAITING && encounter.getStatus() != EncounterStatus.IN_CONSULTATION
                && !awaitingEmergencyDoctor(encounter)) {
            throw ApiException.conflict("Vital signs can be recorded only before or during consultation");
        }
        VitalSign vitalSign = new VitalSign();
        vitalSign.setEncounterId(encounterId);
        vitalSign.setSystolic(request.systolic());
        vitalSign.setDiastolic(request.diastolic());
        vitalSign.setHeartRate(request.heartRate());
        vitalSign.setRespiratoryRate(request.respiratoryRate());
        vitalSign.setTemperature(request.temperature());
        vitalSign.setWeight(request.weight());
        vitalSign.setHeight(request.height());
        vitalSign.setRecordedBy(Current.userId());
        return vitalSigns.save(vitalSign);
    }

    @Override
    @Transactional
    public List<VitalSign> vitalSigns(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        audit.record(AuditService.READ, "VitalSign", encounterId, encounter.getPatientId());
        return vitalSigns.findByEncounterIdOrderByCreatedAt(encounterId);
    }

    @Override
    @Transactional
    public ProgressNote addProgressNote(UUID encounterId, ProgressNoteRequest request) {
        Encounter encounter = encounterService.get(encounterId);
        boolean stay = encounter.getType() != EncounterType.AMB && encounter.getStatus() == EncounterStatus.IN_CONSULTATION;
        if (!stay && !awaitingEmergencyDoctor(encounter)) {
            throw ApiException.conflict("Progress notes can be added only during an inpatient stay or emergency care");
        }
        ProgressNote note = new ProgressNote();
        note.setEncounterId(encounterId);
        note.setAuthorId(Current.userId());
        note.setAuthorRole(Current.hasRole(Role.DOCTOR) ? Role.DOCTOR : Role.NURSE);
        note.setSubjective(request.subjective());
        note.setObjective(request.objective());
        note.setAssessment(request.assessment());
        note.setPlan(request.plan());
        return progressNotes.save(note);
    }

    @Override
    @Transactional
    public List<ProgressNote> progressNotes(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        audit.record(AuditService.READ, "ProgressNote", encounterId, encounter.getPatientId());
        return progressNotes.findByEncounterIdOrderByCreatedAt(encounterId);
    }

    @Override
    @Transactional
    public NoteResponse saveDraft(UUID encounterId, NoteRequest request) {
        Encounter encounter = encounterService.get(encounterId);
        if (encounter.getStatus() != EncounterStatus.IN_CONSULTATION) {
            throw ApiException.conflict("The clinical note can be written only while the encounter is IN_CONSULTATION");
        }
        encounterService.requireAssignedDoctor(encounter);
        List<DiagnosisRequest> requestedDiagnoses = request.diagnoses() == null ? List.of() : request.diagnoses();
        List<ProcedureRequest> requestedProcedures = request.procedures() == null ? List.of() : request.procedures();
        validateDiagnoses(requestedDiagnoses);

        ClinicalNote note = notes.findByEncounterId(encounterId).orElseGet(() -> {
            ClinicalNote created = new ClinicalNote();
            created.setEncounterId(encounterId);
            created.setPatientId(encounter.getPatientId());
            created.setAuthorId(Current.userId());
            created.setStatus(ClinicalNoteStatus.DRAFT);
            return created;
        });
        requireDraft(note);
        note.setSubjective(request.subjective());
        note.setObjective(request.objective());
        note.setAssessment(request.assessment());
        note.setPlan(request.plan());
        notes.saveAndFlush(note);

        diagnoses.deleteByNoteId(note.getId());
        procedures.deleteByNoteId(note.getId());
        for (DiagnosisRequest requested : requestedDiagnoses) {
            Diagnosis diagnosis = new Diagnosis();
            diagnosis.setNoteId(note.getId());
            diagnosis.setIcd10Code(requested.icd10Code().trim().toUpperCase());
            diagnosis.setPrimary(requested.isPrimary());
            diagnoses.save(diagnosis);
        }
        for (ProcedureRequest requested : requestedProcedures) {
            MedicalService service = services.findById(requested.serviceId()).orElseThrow(() -> ApiException.notFound("Service"));
            if (service.getCategory() != ServiceCategory.PROCEDURE) {
                throw ApiException.badRequest(service.getName() + " is not a procedure");
            }
            Procedure procedure = new Procedure();
            procedure.setNoteId(note.getId());
            procedure.setServiceId(service.getId());
            procedure.setQuantity(requested.quantity());
            procedures.save(procedure);
        }
        return toResponse(note);
    }

    @Override
    @Transactional
    public NoteResponse sign(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        encounterService.requireAssignedDoctor(encounter);
        ClinicalNote note = findByEncounter(encounterId);
        requireDraft(note);
        if (!diagnoses.existsByNoteIdAndPrimaryTrue(note.getId())) {
            throw ApiException.conflict("A primary diagnosis is required before signing");
        }
        note.setStatus(ClinicalNoteStatus.SIGNED);
        note.setSignedAt(Instant.now());
        note.setSignedBy(Current.userId());
        notes.saveAndFlush(note);
        if (encounter.getType() != EncounterType.IMP) {
            encounterService.transition(encounterId,
                    prescriptionService.hasItems(encounterId) ? EncounterStatus.PHARMACY : EncounterStatus.BILLING, null);
        }
        return toResponse(note);
    }

    @Override
    @Transactional
    public NoteResponse get(UUID encounterId) {
        ClinicalNote note = findByEncounter(encounterId);
        audit.record(AuditService.READ, NOTE, note.getId(), note.getPatientId());
        return toResponse(note);
    }

    @Override
    @Transactional
    public Addendum addAddendum(UUID encounterId, String text) {
        ClinicalNote note = findByEncounter(encounterId);
        if (note.getStatus() != ClinicalNoteStatus.SIGNED) {
            throw ApiException.conflict("An addendum can be added only to a signed note");
        }
        Addendum addendum = new Addendum();
        addendum.setNoteId(note.getId());
        addendum.setText(text);
        addendum.setAuthorId(Current.userId());
        return addenda.save(addendum);
    }

    @Override
    @Transactional
    public List<NoteResponse> patientHistory(UUID patientId) {
        entityManager.unwrap(Session.class).disableFilter(FacilityEntity.FILTER);
        audit.record(AuditService.READ, "PatientHistory", patientId, patientId);
        return notes.findByPatientIdAndStatusOrderBySignedAtDesc(patientId, ClinicalNoteStatus.SIGNED).stream()
                .map(this::toResponse)
                .toList();
    }

    private static boolean awaitingEmergencyDoctor(Encounter encounter) {
        return encounter.getType() == EncounterType.EMER && encounter.getStatus() == EncounterStatus.REGISTERED;
    }

    private ClinicalNote findByEncounter(UUID encounterId) {
        return notes.findByEncounterId(encounterId).orElseThrow(() -> ApiException.notFound("Clinical note"));
    }

    private static void requireDraft(ClinicalNote note) {
        if (note.getStatus() == ClinicalNoteStatus.SIGNED) {
            throw ApiException.conflict("A signed clinical note cannot be changed");
        }
    }

    private void validateDiagnoses(List<DiagnosisRequest> requested) {
        if (requested.stream().filter(DiagnosisRequest::isPrimary).count() > 1) {
            throw ApiException.badRequest("Only one diagnosis can be primary");
        }
        Set<String> codes = new HashSet<>();
        for (DiagnosisRequest diagnosis : requested) {
            if (!codes.add(diagnosis.icd10Code().trim().toUpperCase())) {
                throw ApiException.badRequest("Duplicate diagnosis " + diagnosis.icd10Code());
            }
        }
        if (icd10.findByCodeIn(codes).size() != codes.size()) {
            throw ApiException.badRequest("Unknown ICD-10 code");
        }
    }

    private NoteResponse toResponse(ClinicalNote note) {
        return new NoteResponse(note, diagnoses.findByNoteId(note.getId()), procedures.findByNoteId(note.getId()),
                addenda.findByNoteIdOrderByCreatedAt(note.getId()));
    }
}
