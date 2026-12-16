package org.iqmalr.hms.encounter;

import java.util.Map;
import java.util.Set;

public enum EncounterStatus {
    REGISTERED, WAITING, IN_CONSULTATION, PHARMACY, BILLING, COMPLETED, CANCELLED;

    private static final Map<EncounterStatus, Set<EncounterStatus>> ALLOWED = Map.of(
            REGISTERED, Set.of(WAITING, CANCELLED),
            WAITING, Set.of(IN_CONSULTATION, CANCELLED),
            IN_CONSULTATION, Set.of(PHARMACY, BILLING, CANCELLED),
            PHARMACY, Set.of(BILLING),
            BILLING, Set.of(COMPLETED));

    public boolean canMoveTo(EncounterStatus target) {
        return ALLOWED.getOrDefault(this, Set.of()).contains(target);
    }
}
