package org.iqmalr.hms.common;

import java.util.Set;
import java.util.UUID;

public record CurrentUser(UUID id, String username, UUID facilityId, Set<Role> roles) {
}
