package org.iqmalr.hms.model.response;

import org.iqmalr.hms.entity.DispenseItem;
import org.iqmalr.hms.entity.Prescription;
import org.iqmalr.hms.entity.PrescriptionItem;
import java.util.List;

public record PrescriptionResponse(Prescription prescription, List<PrescriptionItem> items, List<DispenseItem> dispensed) {
}
