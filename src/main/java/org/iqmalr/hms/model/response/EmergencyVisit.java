package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.TriageLevel;
import org.iqmalr.hms.entity.Encounter;

public record EmergencyVisit(Encounter encounter, TriageLevel level) {
}
