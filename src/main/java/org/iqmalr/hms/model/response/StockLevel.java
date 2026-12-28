package org.iqmalr.hms.model.response;

import java.util.UUID;

public record StockLevel(UUID medicineId, String medicineName, String unit, long onHand, long expired) {
}
