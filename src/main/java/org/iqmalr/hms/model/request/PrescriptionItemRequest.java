package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record PrescriptionItemRequest(@NotNull UUID medicineId,
                                      @Min(1) int quantity,
                                      @Size(max = 500) String instructions,
                                      @Size(max = 50) String compoundGroup,
                                      @Size(max = 500) String allergyOverrideReason,
                                      @Min(1) Integer compoundQuantity,
                                      @Pattern(regexp = "[A-Z]{2,10}") String compoundForm) {
}
