package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
import java.util.Set;
import java.util.UUID;

public record FacilitiesRequest(@NotNull Set<UUID> facilityIds) {
}
