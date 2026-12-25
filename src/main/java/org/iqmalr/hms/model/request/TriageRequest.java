package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.iqmalr.hms.constant.ArrivalMode;
import org.iqmalr.hms.constant.TriageLevel;

public record TriageRequest(@NotNull TriageLevel level,
                            @NotNull ArrivalMode arrivalMode,
                            @NotNull Boolean referred,
                            @NotBlank @Size(max = 500) String chiefComplaint,
                            @Size(max = 500) String airway,
                            @Size(max = 500) String breathing,
                            @Size(max = 500) String circulation,
                            @Size(max = 500) String disability,
                            @Size(max = 500) String exposure) {
}
