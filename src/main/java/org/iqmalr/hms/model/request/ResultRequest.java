package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResultRequest(@NotBlank @Size(max = 10000) String result,
                            @Size(max = 2000) String impression) {
}
