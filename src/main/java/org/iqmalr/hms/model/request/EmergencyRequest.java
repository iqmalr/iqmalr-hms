package org.iqmalr.hms.model.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.iqmalr.hms.constant.Sex;

import java.util.UUID;

public record EmergencyRequest(UUID patientId, @Valid Unidentified unidentified,
                               @NotNull UUID departmentId, @NotNull UUID practitionerId) {
    public record Unidentified(@NotNull Sex sex, @NotNull @Min(0) @Max(130) Integer estimatedAge) {
    }
}
