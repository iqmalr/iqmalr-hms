package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;
import org.iqmalr.hms.constant.PaymentMethod;

public record SettleRequest(@NotNull PaymentMethod refundMethod) {
}
