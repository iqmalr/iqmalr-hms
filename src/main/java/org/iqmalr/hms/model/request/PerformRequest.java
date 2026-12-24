package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PerformRequest(@Size(max = 100) String specimen,
                             @Pattern(regexp = "\\d{6,18}") String specimenCode) {
}
