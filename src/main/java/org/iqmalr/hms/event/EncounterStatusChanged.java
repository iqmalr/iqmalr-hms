package org.iqmalr.hms.event;

import org.iqmalr.hms.constant.EncounterStatus;
import org.iqmalr.hms.entity.Encounter;

public record EncounterStatusChanged(Encounter encounter, EncounterStatus from, EncounterStatus to) {
}
