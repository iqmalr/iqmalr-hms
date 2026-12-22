package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.iqmalr.hms.constant.Role;
import org.springframework.web.bind.annotation.*;
import java.util.Set;
import java.util.UUID;

public record CreateUserRequest(@NotBlank @Size(max = 50) String username,
                                @NotBlank @Size(min = 8, max = 72) String password,
                                @NotEmpty Set<Role> roles,
                                Set<UUID> facilityIds) {
}
