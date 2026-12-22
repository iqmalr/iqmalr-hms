package org.iqmalr.hms.model.request;

import org.iqmalr.hms.constant.PaymentMethod;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentRequest(@Min(1) long amount, @NotNull PaymentMethod method, @Size(max = 100) String reference) {
}
