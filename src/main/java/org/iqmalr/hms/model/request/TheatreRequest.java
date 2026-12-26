package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TheatreRequest(@NotBlank @Size(max = 100) String name) {
}
