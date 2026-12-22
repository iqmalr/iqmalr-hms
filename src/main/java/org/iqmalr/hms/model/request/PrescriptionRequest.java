package org.iqmalr.hms.model.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record PrescriptionRequest(@NotNull @Valid List<PrescriptionItemRequest> items) {
}
