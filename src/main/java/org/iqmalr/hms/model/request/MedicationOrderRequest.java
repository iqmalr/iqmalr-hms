package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record MedicationOrderRequest(@NotNull UUID medicineId,
                                     @Min(1) int quantity,
                                     @Size(max = 500) String instructions,
                                     @Size(max = 500) String allergyOverrideReason) {
}
