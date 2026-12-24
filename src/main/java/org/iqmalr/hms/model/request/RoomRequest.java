package org.iqmalr.hms.model.request;

import org.iqmalr.hms.constant.CareClass;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RoomRequest(@NotNull UUID wardId, @NotBlank @Size(max = 100) String name, @NotNull CareClass careClass,
                          @PositiveOrZero Long dailyRate) {
}
