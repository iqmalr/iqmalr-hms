package org.iqmalr.hms.model.request;

import org.iqmalr.hms.entity.Addendum;
import org.iqmalr.hms.entity.ClinicalNote;
import org.iqmalr.hms.entity.Diagnosis;
import org.iqmalr.hms.entity.Procedure;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class EmrDto {
    private EmrDto() {
    }

    public record VitalSignRequest(@Min(30) @Max(300) Integer systolic,
                                   @Min(20) @Max(200) Integer diastolic,
                                   @Min(20) @Max(300) Integer heartRate,
                                   @Min(4) @Max(80) Integer respiratoryRate,
                                   @DecimalMin("25.0") @DecimalMax("45.0") BigDecimal temperature,
                                   @DecimalMin("0.3") @DecimalMax("500.0") BigDecimal weight,
                                   @DecimalMin("20.0") @DecimalMax("260.0") BigDecimal height) {
    }

    public record DiagnosisRequest(@NotBlank String icd10Code, Boolean primary) {
        public boolean isPrimary() {
            return Boolean.TRUE.equals(primary);
        }
    }

    public record ProcedureRequest(@NotNull UUID serviceId, @Min(1) int quantity) {
    }

    public record NoteRequest(String subjective, String objective, String assessment, String plan,
                              @Valid List<DiagnosisRequest> diagnoses,
                              @Valid List<ProcedureRequest> procedures) {
    }

    public record AddendumRequest(@NotBlank String text) {
    }

    public record NoteResponse(ClinicalNote note, List<Diagnosis> diagnoses, List<Procedure> procedures, List<Addendum> addenda) {
    }
}
