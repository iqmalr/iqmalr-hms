package org.iqmalr.hms.model.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record PurchaseOrderRequest(@NotNull UUID supplierId, @NotEmpty List<@NotNull @Valid Item> items) {
    public record Item(@NotNull UUID medicineId, @Min(1) int quantity, @Min(0) long unitPrice) {
    }
}
