package org.iqmalr.hms.security;

import java.util.UUID;
import java.util.function.Supplier;

public class FacilityIdResolver implements Supplier<UUID> {
    private static final UUID NO_FACILITY = new UUID(0, 0);

    @Override
    public UUID get() {
        UUID facilityId = Current.facilityId();
        return facilityId == null ? NO_FACILITY : facilityId;
    }
}
