package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ProcedureRequest(@NotNull UUID serviceId, @Min(1) int quantity) {
}
