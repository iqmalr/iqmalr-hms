package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MedicineRequest(@NotBlank @Size(max = 200) String name,
                              @NotBlank @Size(max = 30) String unit,
                              @Pattern(regexp = "9[23]\\d{6}") String kfaCode) {
}
