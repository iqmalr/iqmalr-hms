package org.iqmalr.hms.security;

import org.iqmalr.hms.constant.Role;
import java.util.Set;
import java.util.UUID;

public record CurrentUser(UUID id, String username, UUID facilityId, Set<Role> roles) {
}
