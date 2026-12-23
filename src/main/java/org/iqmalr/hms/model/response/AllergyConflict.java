package org.iqmalr.hms.model.response;

import java.util.UUID;

public record AllergyConflict(UUID medicineId, String medicineName, String allergy) {
}
