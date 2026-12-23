package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.PositiveOrZero;

public record PriceRequest(@PositiveOrZero long price) {
}
