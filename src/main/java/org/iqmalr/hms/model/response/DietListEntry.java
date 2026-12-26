package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.DietOrder;

import java.util.List;
import java.util.UUID;

public record DietListEntry(String ward, String room, String bed, UUID encounterId, String mrn, String patientName,
                            List<String> foodAllergies, DietOrder diet) {
}
