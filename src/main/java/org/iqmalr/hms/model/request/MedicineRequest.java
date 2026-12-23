package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MedicineRequest(@NotBlank @Size(max = 200) String name,
                              @NotBlank @Size(max = 30) String unit,
                              @Size(max = 30) String kfaCode) {
}
