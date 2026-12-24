package org.iqmalr.hms.constant;

import org.junit.jupiter.api.Test;

import static org.iqmalr.hms.constant.EncounterStatus.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EncounterTypeTest {
    @Test
    void eachTypeHasItsOwnFlow() {
        assertTrue(EncounterType.AMB.allows(REGISTERED, WAITING));
        assertFalse(EncounterType.AMB.allows(REGISTERED, IN_CONSULTATION));
        assertTrue(EncounterType.IMP.allows(REGISTERED, IN_CONSULTATION));
        assertFalse(EncounterType.IMP.allows(REGISTERED, WAITING));
        assertFalse(EncounterType.IMP.allows(IN_CONSULTATION, CANCELLED));
        assertTrue(EncounterType.EMER.allows(IN_CONSULTATION, PHARMACY));
    }
}
