package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.EncounterType;
import org.iqmalr.hms.constant.PayerType;
import org.iqmalr.hms.entity.InvoiceItem;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ClaimData(UUID encounterId, UUID sourceEncounterId, EncounterType type, LocalDate admissionDate,
                        LocalDate dischargeDate, long lengthOfStay, UUID patientId, PayerType payerType, String bpjsNumber,
                        String sepNumber, UUID practitionerId, List<Diagnosis> diagnoses, List<Procedure> procedures,
                        long totalCharges, List<InvoiceItem> charges) {
    public record Diagnosis(String code, String description, boolean primary) {
    }

    public record Procedure(String icd9Code, String name, int quantity) {
    }
}
