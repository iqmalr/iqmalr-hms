package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record BedRequest(@NotNull UUID roomId, @NotBlank @Size(max = 20) String code,
                         @Size(max = 100) String satusehatLocationId) {
}
