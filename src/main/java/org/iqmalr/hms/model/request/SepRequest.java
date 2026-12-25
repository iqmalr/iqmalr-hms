package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SepRequest(@NotBlank @Size(max = 10) String diagnosisCode) {
}
