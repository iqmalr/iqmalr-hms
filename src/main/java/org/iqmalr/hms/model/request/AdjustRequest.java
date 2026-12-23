package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdjustRequest(int quantity, @NotBlank @Size(max = 500) String reason) {
}
