package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.MedicationAdministration;
import org.iqmalr.hms.entity.MedicationOrder;

import java.util.List;

public record MedicationOrderResponse(MedicationOrder order, List<MedicationAdministration> administrations) {
}
