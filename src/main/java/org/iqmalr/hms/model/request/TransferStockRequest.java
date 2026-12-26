package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.Min;

import java.util.UUID;

public record TransferStockRequest(UUID depotId, @Min(1) int quantity) {
}
