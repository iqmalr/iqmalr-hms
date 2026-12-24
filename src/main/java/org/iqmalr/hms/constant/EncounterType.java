package org.iqmalr.hms.constant;

import java.util.Map;
import java.util.Set;

import static org.iqmalr.hms.constant.EncounterStatus.*;

public enum EncounterType {
    AMB(Map.of(
            REGISTERED, Set.of(WAITING, CANCELLED),
            WAITING, Set.of(IN_CONSULTATION, CANCELLED),
            IN_CONSULTATION, Set.of(PHARMACY, BILLING, CANCELLED),
            PHARMACY, Set.of(BILLING),
            BILLING, Set.of(COMPLETED))),
    IMP(Map.of(
            REGISTERED, Set.of(IN_CONSULTATION, CANCELLED),
            IN_CONSULTATION, Set.of(BILLING, CANCELLED),
            BILLING, Set.of(COMPLETED))),
    EMER(Map.of(
            REGISTERED, Set.of(IN_CONSULTATION, CANCELLED),
            IN_CONSULTATION, Set.of(PHARMACY, BILLING),
            PHARMACY, Set.of(BILLING),
            BILLING, Set.of(COMPLETED)));

    private final Map<EncounterStatus, Set<EncounterStatus>> allowed;

    EncounterType(Map<EncounterStatus, Set<EncounterStatus>> allowed) {
        this.allowed = allowed;
    }

    public boolean allows(EncounterStatus from, EncounterStatus to) {
        return allowed.getOrDefault(from, Set.of()).contains(to);
    }
}
