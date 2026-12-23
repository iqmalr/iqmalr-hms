package org.iqmalr.hms.model.response;

import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.entity.UserAccount;
import org.springframework.web.bind.annotation.*;
import java.util.Set;
import java.util.UUID;

public record UserResponse(UUID id, String username, Set<Role> roles, Set<UUID> facilityIds) {
    public static UserResponse of(UserAccount user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getRoles(), user.getFacilityIds());
    }
}
