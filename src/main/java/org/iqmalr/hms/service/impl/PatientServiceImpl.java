package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.constant.AllergyCategory;
import org.iqmalr.hms.service.PatientService;
import org.iqmalr.hms.service.AuditService;
import org.iqmalr.hms.service.CryptoService;
import org.iqmalr.hms.constant.PayerType;
import org.iqmalr.hms.constant.Sex;
import org.iqmalr.hms.entity.Patient;
import org.iqmalr.hms.entity.PatientAllergy;
import org.iqmalr.hms.repository.PatientAllergyRepository;
import org.iqmalr.hms.repository.PatientRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.model.request.AllergyRequest;
import org.iqmalr.hms.model.request.PatientRequest;
import org.iqmalr.hms.model.response.PatientResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PatientServiceImpl implements PatientService {
    private static final int NIK_VISIBLE_DIGITS = 4;
    private static final List<String> PATIENT_TABLES = List.of(
            "t_encounter", "t_invoice", "t_bed_assignment", "t_clinical_note", "m_patient_allergy");

    private final PatientRepository patients;
    private final PatientAllergyRepository allergies;
    private final CryptoService crypto;
    private final AuditService audit;
    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public PatientResponse register(PatientRequest request) {
        validatePayer(request);
        String mrn = nextMrn();
        rejectDuplicates(request, null);
        Patient patient = new Patient();
        patient.setMrn(mrn);
        apply(patient, request);
        return toResponse(patients.save(patient), List.of());
    }

    @Override
    @Transactional
    public PatientResponse registerUnidentified(Sex sex, int estimatedAge) {
        Patient patient = new Patient();
        patient.setMrn(nextMrn());
        patient.setFullName("Unidentified " + sex.name().toLowerCase(Locale.ROOT) + " " + patient.getMrn());
        patient.setBirthDate(Current.today().minusYears(estimatedAge));
        patient.setSex(sex);
        patient.setPayerType(PayerType.SELF_PAY);
        patient.setUnidentified(true);
        return toResponse(patients.save(patient), List.of());
    }

    @Override
    @Transactional
    public PatientResponse merge(UUID sourceId, UUID targetId) {
        jdbc.queryForList("SELECT id FROM m_patient WHERE id = ? FOR UPDATE", sourceId);
        Patient source = find(sourceId);
        Patient target = find(targetId);
        if (!source.isUnidentified() || target.isUnidentified()) {
            throw ApiException.conflict("Only an unidentified patient can be merged, and only into an identified one");
        }
        jdbc.update("UPDATE m_patient SET merged_into_id = ?, deleted_at = now(), updated_at = now() WHERE id = ?", targetId, sourceId);
        PATIENT_TABLES.forEach(table -> jdbc.update("UPDATE " + table + " SET patient_id = ? WHERE patient_id = ?", targetId, sourceId));
        audit.record("MERGE", "Patient", sourceId, targetId);
        return toResponse(target, allergies.findByPatientId(targetId));
    }

    @Override
    @Transactional
    public PatientResponse update(UUID id, PatientRequest request) {
        validatePayer(request);
        Patient patient = find(id);
        rejectDuplicates(request, id);
        apply(patient, request);
        return toResponse(patients.save(patient), allergies.findByPatientId(id));
    }

    @Override
    @Transactional
    public PatientResponse get(UUID id) {
        Patient patient = find(id);
        audit.record(AuditService.READ, "Patient", id, id);
        return toResponse(patient, allergies.findByPatientId(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PatientResponse> search(String mrn, String nik, String name, LocalDate birthDate, Pageable pageable) {
        Specification<Patient> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(mrn)) {
                predicates.add(builder.equal(root.get("mrn"), mrn.trim()));
            }
            if (StringUtils.hasText(nik)) {
                predicates.add(builder.equal(root.get("nikHash"), crypto.hash(nik.trim())));
            }
            if (StringUtils.hasText(name)) {
                predicates.add(builder.like(builder.lower(root.get("fullName")), "%" + name.trim().toLowerCase() + "%"));
            }
            if (birthDate != null) {
                predicates.add(builder.equal(root.get("birthDate"), birthDate));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return patients.findAll(specification, pageable).map(patient -> toResponse(patient, List.of()));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        Patient patient = find(id);
        Long encounters = jdbc.queryForObject("SELECT count(*) FROM t_encounter WHERE patient_id = ?", Long.class, id);
        if (encounters != null && encounters > 0) {
            throw ApiException.conflict("A patient with encounters cannot be deleted");
        }
        patients.delete(patient);
    }

    @Override
    @Transactional
    public PatientAllergy addAllergy(UUID patientId, AllergyRequest request) {
        find(patientId);
        if (request.medicineId() == null && !StringUtils.hasText(request.substanceText())) {
            throw ApiException.badRequest("Either medicineId or substanceText is required");
        }
        AllergyCategory category = request.category() == null && request.medicineId() != null
                ? AllergyCategory.MEDICATION : request.category();
        if (StringUtils.hasText(request.snomedCode()) && category == null) {
            throw ApiException.badRequest("category is required with snomedCode");
        }
        PatientAllergy allergy = new PatientAllergy();
        allergy.setPatientId(patientId);
        allergy.setMedicineId(request.medicineId());
        allergy.setSubstanceText(StringUtils.hasText(request.substanceText()) ? request.substanceText().trim() : null);
        allergy.setNote(request.note());
        allergy.setSnomedCode(StringUtils.hasText(request.snomedCode()) ? request.snomedCode().trim() : null);
        allergy.setCategory(category);
        return allergies.save(allergy);
    }

    @Override
    @Transactional
    public void removeAllergy(UUID patientId, UUID allergyId) {
        allergies.delete(allergies.findByIdAndPatientId(allergyId, patientId)
                .orElseThrow(() -> ApiException.notFound("Allergy")));
    }

    private String nextMrn() {
        Long sequence = jdbc.queryForObject(
                "UPDATE m_mrn_counter SET last_value = last_value + 1 WHERE id = 1 RETURNING last_value", Long.class);
        return "%08d".formatted(Objects.requireNonNull(sequence));
    }

    private Patient find(UUID id) {
        return patients.findById(id).orElseThrow(() -> ApiException.notFound("Patient"));
    }

    private static void validatePayer(PatientRequest request) {
        if (request.payerType() == PayerType.BPJS && !StringUtils.hasText(request.bpjsNumber())) {
            throw ApiException.badRequest("bpjsNumber is required when payerType is BPJS");
        }
    }

    private void rejectDuplicates(PatientRequest request, UUID selfId) {
        if (request.nik() != null) {
            patients.findByNikHash(crypto.hash(request.nik()))
                    .filter(existing -> !existing.getId().equals(selfId))
                    .ifPresent(existing -> {
                        throw ApiException.conflict("A patient with this NIK already exists");
                    });
        }
        if (!request.confirmsNewPerson()) {
            List<PatientResponse> candidates = patients
                    .findByFullNameIgnoreCaseAndBirthDate(request.fullName().trim(), request.birthDate()).stream()
                    .filter(existing -> !existing.getId().equals(selfId))
                    .map(existing -> toResponse(existing, List.of()))
                    .toList();
            if (!candidates.isEmpty()) {
                throw ApiException.conflict(
                        "A patient with the same name and birth date exists; repeat with confirmNewPerson=true if this is a different person",
                        candidates);
            }
        }
    }

    private void apply(Patient patient, PatientRequest request) {
        patient.setNikEncrypted(crypto.encrypt(request.nik()));
        patient.setNikHash(crypto.hash(request.nik()));
        patient.setUnidentified(false);
        patient.setFullName(request.fullName().trim());
        patient.setBirthDate(request.birthDate());
        patient.setSex(request.sex());
        patient.setAddress(request.address());
        patient.setPhone(request.phone());
        patient.setPayerType(request.payerType());
        patient.setBpjsNumber(request.payerType() == PayerType.BPJS ? request.bpjsNumber() : null);
    }

    private PatientResponse toResponse(Patient patient, List<PatientAllergy> patientAllergies) {
        return new PatientResponse(patient.getId(), patient.getMrn(), visibleNik(patient), patient.getFullName(),
                patient.getBirthDate(), patient.getSex(), patient.getAddress(), patient.getPhone(),
                patient.getPayerType(), patient.getBpjsNumber(), patient.getIhsNumber(), patient.isUnidentified(), patientAllergies);
    }

    private String visibleNik(Patient patient) {
        String nik = crypto.decrypt(patient.getNikEncrypted());
        if (nik == null || Current.hasRole(Role.REGISTRATION) || Current.hasRole(Role.ADMIN)) {
            return nik;
        }
        return "*".repeat(nik.length() - NIK_VISIBLE_DIGITS) + nik.substring(nik.length() - NIK_VISIBLE_DIGITS);
    }
}
