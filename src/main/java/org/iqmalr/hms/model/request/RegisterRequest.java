package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

public record RegisterRequest(@NotNull UUID patientId, @NotNull UUID scheduleId, @NotNull LocalDate visitDate) {
}
