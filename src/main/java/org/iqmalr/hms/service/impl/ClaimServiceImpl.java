package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.constant.ClinicalNoteStatus;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.entity.BedAssignment;
import org.iqmalr.hms.entity.ClinicalNote;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.Icd10;
import org.iqmalr.hms.entity.InvoiceItem;
import org.iqmalr.hms.entity.MedicalService;
import org.iqmalr.hms.entity.Patient;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.response.ClaimData;
import org.iqmalr.hms.repository.BedAssignmentRepository;
import org.iqmalr.hms.repository.ClinicalNoteRepository;
import org.iqmalr.hms.repository.DiagnosisRepository;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.Icd10Repository;
import org.iqmalr.hms.repository.InvoiceItemRepository;
import org.iqmalr.hms.repository.InvoiceRepository;
import org.iqmalr.hms.repository.MedicalServiceRepository;
import org.iqmalr.hms.repository.PatientRepository;
import org.iqmalr.hms.repository.ProcedureRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.ClaimService;
import org.iqmalr.hms.service.EncounterService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClaimServiceImpl implements ClaimService {
    private final EncounterService encounterService;
    private final EncounterRepository encounters;
    private final PatientRepository patients;
    private final ClinicalNoteRepository notes;
    private final DiagnosisRepository diagnoses;
    private final ProcedureRepository procedures;
    private final Icd10Repository icd10;
    private final MedicalServiceRepository services;
    private final InvoiceRepository invoices;
    private final InvoiceItemRepository invoiceItems;
    private final BedAssignmentRepository bedAssignments;
    private final AuditService audit;

    @Override
    @Transactional
    public ClaimData claimData(UUID encounterId) {
        Encounter encounter = encounterService.get(encounterId);
        if (encounter.getStatus() != EncounterStatus.BILLING && encounter.getStatus() != EncounterStatus.COMPLETED) {
            throw ApiException.conflict("Claim data is available once care has ended");
        }
        if (encounters.existsBySourceEncounterIdAndStatusNot(encounterId, EncounterStatus.CANCELLED)) {
            throw ApiException.conflict("This visit is claimed with the admission that followed it");
        }
        ClinicalNote note = signedNote(encounterId);
        if (note == null) {
            throw ApiException.conflict("The clinical note is not signed");
        }
        Encounter source = encounter.getSourceEncounterId() == null ? null : encounterService.get(encounter.getSourceEncounterId());
        List<ClaimData.Diagnosis> codedDiagnoses = new ArrayList<>(diagnosesOf(note));
        List<ClaimData.Procedure> codedProcedures = new ArrayList<>(proceduresOf(note));
        List<InvoiceItem> charges = new ArrayList<>(chargesOf(encounterId));
        if (source != null) {
            ClinicalNote earlier = signedNote(source.getId());
            if (earlier != null) {
                diagnosesOf(earlier).stream()
                        .filter(found -> codedDiagnoses.stream().noneMatch(known -> known.code().equals(found.code())))
                        .forEach(found -> codedDiagnoses.add(new ClaimData.Diagnosis(found.code(), found.description(), false)));
                codedProcedures.addAll(proceduresOf(earlier));
            }
            charges.addAll(chargesOf(source.getId()));
        }
        LocalDate admitted = source == null ? encounter.getVisitDate() : source.getVisitDate();
        LocalDate discharged = dischargeDate(encounter);
        Patient patient = patients.findById(encounter.getPatientId()).orElseThrow(() -> ApiException.notFound("Patient"));
        String sepNumber = encounter.getSepNumber() == null && source != null ? source.getSepNumber() : encounter.getSepNumber();
        audit.record(AuditService.READ, "ClaimData", encounterId, encounter.getPatientId());
        return new ClaimData(encounterId, encounter.getSourceEncounterId(), encounter.getType(), admitted, discharged,
                Math.max(1, ChronoUnit.DAYS.between(admitted, discharged)), patient.getId(), patient.getPayerType(),
                patient.getBpjsNumber(), sepNumber, encounter.getPractitionerId(), codedDiagnoses, codedProcedures,
                charges.stream().mapToLong(InvoiceItem::getAmount).sum(), charges);
    }

    private ClinicalNote signedNote(UUID encounterId) {
        return notes.findByEncounterId(encounterId).filter(note -> note.getStatus() == ClinicalNoteStatus.SIGNED).orElse(null);
    }

    private List<ClaimData.Diagnosis> diagnosesOf(ClinicalNote note) {
        return diagnoses.findByNoteId(note.getId()).stream()
                .map(diagnosis -> new ClaimData.Diagnosis(diagnosis.getIcd10Code(),
                        icd10.findByCodeIn(List.of(diagnosis.getIcd10Code())).stream().map(Icd10::getDescription).findFirst().orElse(null),
                        diagnosis.isPrimary()))
                .sorted(Comparator.comparing(ClaimData.Diagnosis::primary).reversed().thenComparing(ClaimData.Diagnosis::code))
                .toList();
    }

    private List<ClaimData.Procedure> proceduresOf(ClinicalNote note) {
        return procedures.findByNoteId(note.getId()).stream()
                .map(procedure -> {
                    MedicalService service = services.findById(procedure.getServiceId())
                            .orElseThrow(() -> ApiException.notFound("Service"));
                    return new ClaimData.Procedure(service.getIcd9Code(), service.getName(), procedure.getQuantity());
                })
                .toList();
    }

    private List<InvoiceItem> chargesOf(UUID encounterId) {
        return invoices.findByEncounterId(encounterId)
                .map(invoice -> invoiceItems.findByInvoiceIdOrderByCreatedAt(invoice.getId()))
                .orElse(List.of());
    }

    private LocalDate dischargeDate(Encounter encounter) {
        if (encounter.getType() != EncounterType.IMP) {
            return encounter.getVisitDate();
        }
        return bedAssignments.findByEncounterIdOrderByAssignedAt(encounter.getId()).stream()
                .map(BedAssignment::getReleasedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .map(released -> LocalDate.ofInstant(released, Current.ZONE))
                .orElse(encounter.getVisitDate());
    }
}
