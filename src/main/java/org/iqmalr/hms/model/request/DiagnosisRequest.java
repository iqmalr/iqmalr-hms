package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;

public record DiagnosisRequest(@NotBlank String icd10Code, Boolean primary) {
    public boolean isPrimary() {
        return Boolean.TRUE.equals(primary);
    }
}
