package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotEmpty;
import org.iqmalr.hms.constant.Role;
import org.springframework.web.bind.annotation.*;
import java.util.Set;

public record RolesRequest(@NotEmpty Set<Role> roles) {
}
