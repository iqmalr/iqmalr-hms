package org.iqmalr.hms.security;

import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.exception.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

public final class Current {
    public static final ZoneId ZONE = ZoneId.of("Asia/Jakarta");

    private Current() {
    }

    public static CurrentUser user() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof CurrentUser user ? user : null;
    }

    public static UUID userId() {
        CurrentUser user = user();
        return user == null ? null : user.id();
    }

    public static UUID facilityId() {
        CurrentUser user = user();
        return user == null ? null : user.facilityId();
    }

    public static UUID requireFacility() {
        UUID facilityId = facilityId();
        if (facilityId == null) {
            throw ApiException.conflict("No active facility: log in with a facility or switch facility first");
        }
        return facilityId;
    }

    public static boolean hasRole(Role role) {
        CurrentUser user = user();
        return user != null && user.roles().contains(role);
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }
}
