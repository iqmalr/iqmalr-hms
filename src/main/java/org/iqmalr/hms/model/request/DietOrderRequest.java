package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.iqmalr.hms.constant.DietForm;

public record DietOrderRequest(@NotNull DietForm form, @Size(max = 500) String instructions) {
}
