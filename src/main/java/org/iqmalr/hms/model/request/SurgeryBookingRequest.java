package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public record SurgeryBookingRequest(@NotNull UUID theatreId, @NotNull UUID surgeonId,
                                    @NotNull Instant startsAt, @NotNull Instant endsAt) {
}
