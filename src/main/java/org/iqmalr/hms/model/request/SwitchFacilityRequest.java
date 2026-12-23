package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

public record SwitchFacilityRequest(@NotNull UUID facilityId) {
}
