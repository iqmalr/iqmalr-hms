package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.iqmalr.hms.constant.ReferralDirection;

public record ReferralRequest(@NotNull ReferralDirection direction,
                              @NotBlank @Size(max = 150) String facilityName,
                              @Size(max = 50) String referralNumber,
                              @NotBlank @Size(max = 10) String diagnosisCode,
                              @NotBlank @Size(max = 500) String reason) {
}
