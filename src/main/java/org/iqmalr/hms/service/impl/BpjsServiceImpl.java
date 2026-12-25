package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.client.BpjsClient;
import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.constant.PayerType;
import org.iqmalr.hms.entity.Encounter;
import org.iqmalr.hms.entity.Patient;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.response.BpjsEligibility;
import org.iqmalr.hms.repository.EncounterRepository;
import org.iqmalr.hms.repository.Icd10Repository;
import org.iqmalr.hms.repository.PatientRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.service.BpjsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BpjsServiceImpl implements BpjsService {
    private static final String ACTIVE = "0";

    private final BpjsClient client;
    private final EncounterRepository encounters;
    private final PatientRepository patients;
    private final Icd10Repository icd10;
    private final JdbcTemplate jdbc;

    @Value("${iqmalrhms.bpjs.ppk-code}")
    private String ppkCode;

    @Override
    @Transactional(readOnly = true)
    public BpjsEligibility eligibility(UUID patientId) {
        return participant(cardHolder(patientId), Current.today());
    }

    @Override
    @Transactional
    public Encounter createSep(UUID encounterId, String diagnosisCode) {
        Encounter encounter = locked(encounterId);
        if (encounter.getStatus() == EncounterStatus.CANCELLED) {
            throw ApiException.conflict("The encounter is cancelled");
        }
        if (encounter.getSepNumber() != null) {
            throw ApiException.conflict("The encounter already has SEP " + encounter.getSepNumber());
        }
        if (icd10.findByCodeIn(List.of(diagnosisCode)).isEmpty()) {
            throw ApiException.badRequest("Unknown ICD-10 code " + diagnosisCode);
        }
        Patient patient = cardHolder(encounter.getPatientId());
        BpjsEligibility eligibility = participant(patient, encounter.getVisitDate());
        if (!eligibility.active()) {
            throw ApiException.conflict("The BPJS participant is not active: " + eligibility.status());
        }
        Map<String, Object> sep = new LinkedHashMap<>();
        sep.put("noKartu", patient.getBpjsNumber());
        sep.put("tglSep", encounter.getVisitDate().toString());
        sep.put("ppkPelayanan", ppkCode);
        sep.put("jnsPelayanan", encounter.getType() == EncounterType.IMP ? "1" : "2");
        sep.put("klsRawat", Map.of("klsRawatHak", eligibility.classCode()));
        sep.put("noMR", patient.getMrn());
        sep.put("diagAwal", diagnosisCode);
        sep.put("user", Current.userId().toString());
        encounter.setSepNumber(client.insertSep(sep));
        return encounters.saveAndFlush(encounter);
    }

    @Override
    @Transactional
    public Encounter deleteSep(UUID encounterId) {
        Encounter encounter = locked(encounterId);
        if (encounter.getSepNumber() == null) {
            throw ApiException.notFound("SEP");
        }
        client.deleteSep(encounter.getSepNumber(), Current.userId().toString());
        encounter.setSepNumber(null);
        return encounters.saveAndFlush(encounter);
    }

    private Encounter locked(UUID encounterId) {
        jdbc.queryForList("SELECT id FROM t_encounter WHERE id = ? FOR UPDATE", encounterId);
        return encounters.findById(encounterId).orElseThrow(() -> ApiException.notFound("Encounter"));
    }

    private Patient cardHolder(UUID patientId) {
        Patient patient = patients.findById(patientId).orElseThrow(() -> ApiException.notFound("Patient"));
        if (patient.getPayerType() != PayerType.BPJS) {
            throw ApiException.conflict("The patient is not registered as a BPJS payer");
        }
        if (!patient.getBpjsNumber().matches("\\d{13}")) {
            throw ApiException.conflict("The BPJS card number must be 13 digits");
        }
        return patient;
    }

    private BpjsEligibility participant(Patient patient, LocalDate date) {
        JsonNode participant = client.participant(patient.getBpjsNumber(), date);
        return new BpjsEligibility(patient.getBpjsNumber(), participant.path("nama").asString(""),
                ACTIVE.equals(participant.path("statusPeserta").path("kode").asString("")),
                participant.path("statusPeserta").path("keterangan").asString(""),
                participant.path("hakKelas").path("kode").asString(""),
                participant.path("jenisPeserta").path("keterangan").asString(""));
    }
}
