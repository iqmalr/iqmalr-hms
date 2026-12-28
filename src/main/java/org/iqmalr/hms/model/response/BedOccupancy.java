package org.iqmalr.hms.model.response;

import java.util.UUID;

public record BedOccupancy(UUID wardId, String wardName, long beds, long occupied) {
}
