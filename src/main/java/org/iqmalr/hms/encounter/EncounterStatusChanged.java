package org.iqmalr.hms.encounter;

public record EncounterStatusChanged(Encounter encounter, EncounterStatus from, EncounterStatus to) {
}
