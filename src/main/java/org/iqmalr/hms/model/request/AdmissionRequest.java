package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AdmissionRequest(@NotNull UUID patientId, @NotNull UUID bedId, @NotNull UUID departmentId,
                               @NotNull UUID practitionerId, UUID sourceEncounterId) {
}
